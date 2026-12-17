package cn.codelyy.store.agent;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

@Service
public class AgentSelfTest {
    private final AgentService service;
    private final ObjectMapper json;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    public AgentSelfTest(AgentService service,ObjectMapper json){this.service=service;this.json=json;}
    private JsonNode call(ObjectNode config,String method,String path,JsonNode body,int expected) throws Exception {
        String base="http://localhost:8080";
        var builder=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(10))
            .header("Authorization","Bearer "+config.path("apiKey").asText()).header("API-Version","2026-11-19");
        if(method.equals("POST"))builder.header("Idempotency-Key",UUID.randomUUID().toString());
        builder.header("Content-Type","application/json").method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body.toString()));
        var response=client.send(builder.build(),HttpResponse.BodyHandlers.ofString());
        if(response.statusCode()!=expected)throw new IllegalStateException(path+" 返回 "+response.statusCode());
        return json.readTree(response.body());
    }
    public ObjectNode invoke(ObjectNode request) throws Exception {
        String method=request.path("method").asText(),path=request.path("path").asText();
        if(!Set.of("GET","POST","PUT").contains(method) || !path.matches("/(api/agent/(feed|chat)(\\?page=[0-9]+&size=[0-9]+)?|carts(/[A-Za-z0-9_-]+(/cancel)?)?|checkout_sessions(/[A-Za-z0-9_-]+(/(complete|cancel))?)?|\\.well-known/acp\\.json)"))
            throw new AgentException(400,"INVALID_PARAMS","仅允许联调智能体协议接口","path");
        ObjectNode config=service.settings();String base="http://localhost:8080";
        var builder=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(12))
            .header("Authorization","Bearer "+config.path("apiKey").asText()).header("API-Version","2026-11-19");
        if(method.equals("POST")) {
            String key=request.path("key").asText();
            if(key.isBlank())throw new AgentException(400,"INVALID_PARAMS","请提供幂等键","Idempotency-Key");
            builder.header("Idempotency-Key",key);
        }
        String body=request.path("body").isObject()?request.get("body").toString():"{}";
        builder.header("Content-Type","application/json").method(method,method.equals("GET")?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body));
        long start=System.nanoTime();
        try {
            var response=client.send(builder.build(),HttpResponse.BodyHandlers.ofString());
            ObjectNode result=json.createObjectNode().put("status",response.statusCode()).put("elapsed",(System.nanoTime()-start)/1_000_000)
                .put("replayed",response.headers().firstValue("Idempotent-Replayed").orElse("false"));
            result.set("body",json.readTree(response.body()));return result;
        } catch(InterruptedException error) {
            Thread.currentThread().interrupt();throw new AgentException(503,"INTERNAL_ERROR","联调请求已中断","");
        } catch(Exception error){throw new AgentException(503,"INTERNAL_ERROR","联调连接失败，请检查后端服务状态","");}
    }
    public ObjectNode run(){
        ObjectNode config=service.settings();ObjectNode result=json.createObjectNode().put("target", "local");ArrayNode checks=result.putArray("checks");
        for(String name:List.of("发现文档","商品 feed","购物车","结算会话","商家智能体")) {
            ObjectNode check=checks.addObject().put("name",name);long start=System.nanoTime();
            try {
                switch(name) {
                    case "发现文档" -> {var value=call(config,"GET","/.well-known/acp.json",null,200);if(!value.path("endpoints").has("agent_chat"))throw new IllegalStateException("发现文档缺少端点");}
                    case "商品 feed" -> {var value=call(config,"GET","/api/agent/feed?page=1&size=50",null,200);if(!value.path("products").isArray())throw new IllegalStateException("商品数组缺失");for(JsonNode product:value.path("products"))for(JsonNode image:product.path("images")) {
                            if(!image.asText().startsWith("http://localhost:8080/uploads/")) AgentService.publicUrl(image.asText());
                            var probe=client.send(HttpRequest.newBuilder(URI.create(image.asText())).timeout(Duration.ofSeconds(3)).method("HEAD",HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.discarding());
                            if(probe.statusCode()!=200)throw new IllegalStateException("商品图片无法直接访问："+product.path("id").asText());
                        }
                        check.put("detail","当前在售商品 "+value.path("total").asInt()+" 件，当前页图片可直接访问");}
                    case "购物车" -> {
                        var value=call(config,"POST","/carts",json.createObjectNode(),201);String path="/carts/"+value.path("id").asText();
                        call(config,"GET",path,null,200);call(config,"PUT",path,json.createObjectNode().set("line_items",json.createArrayNode()),200);
                        call(config,"POST",path+"/cancel",json.createObjectNode(),200);
                    }
                    case "结算会话" -> {
                        var value=call(config,"POST","/checkout_sessions",json.createObjectNode(),201);String path="/checkout_sessions/"+value.path("id").asText();
                        call(config,"GET",path,null,200);call(config,"POST",path,json.createObjectNode(),200);call(config,"POST",path+"/cancel",json.createObjectNode(),200);
                        check.put("detail","创建、更新、查询、取消已验证。完成下单的库存和幂等请按联调用例执行。");
                    }
                    case "商家智能体" -> {var value=call(config,"POST","/api/agent/chat",json.createObjectNode().put("session_id","selftest-"+UUID.randomUUID()).put("question","如何申请售后？"),200);if(value.path("answer").asText().isBlank())throw new IllegalStateException("答疑为空");}
                    default -> throw new IllegalStateException();
                }
                check.put("passed",true);
            }catch(InterruptedException error){Thread.currentThread().interrupt();check.put("passed",false).put("detail","测试中断");}
            catch(Exception error){check.put("passed",false).put("detail",error.getMessage()==null?"连接失败":error.getMessage());}
            check.put("elapsed",(System.nanoTime()-start)/1_000_000);
        }
        result.put("time",java.time.Instant.now().toString());service.saveSelfTest(result);return result;
    }
}
