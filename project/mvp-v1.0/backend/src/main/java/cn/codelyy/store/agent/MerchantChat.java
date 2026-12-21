package cn.codelyy.store.agent;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

@Service
public class MerchantChat {
    private final AgentService service;
    private final ObjectMapper json;
    private final String apiKey;
    private final String endpoint;
    private final String model;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    public MerchantChat(AgentService service,ObjectMapper json,@Value("${app.agent.model-key:}")String apiKey,
                        @Value("${app.agent.model-url:https://open.bigmodel.cn/api/paas/v4/chat/completions}")String endpoint,
                        @Value("${app.agent.model-name:glm-4-flash-250414}")String model){
        this.service=service;this.json=json;this.apiKey=apiKey;this.endpoint=endpoint;this.model=model;
    }
    public ObjectNode ask(ObjectNode body){
        String question=body.path("question").asText();String session=body.path("session_id").asText();
        if(question.isBlank() || question.length()>2000 || session.isBlank() || session.length()>100)
            throw new AgentException(400,"INVALID_PARAMS","请提供 session_id 及 1 至 2000 字的问题","question/session_id");
        if(apiKey.isBlank())throw new AgentException(503,"INTERNAL_ERROR","商家智能体尚未配置 智谱 API 密钥，请联系卖家","model");
        String productId=body.path("context").path("product_id").asText();
        ObjectNode facts=service.chatFacts(productId);
        ObjectNode request=json.createObjectNode().put("model",model).put("temperature",0.1).put("max_tokens",512).put("stream",false);
        ArrayNode messages=request.putArray("messages");
        messages.addObject().put("role","system").put("content","你是本商城商家答疑助手。仅依据提供的真实数据回答定制、售后和规格问题，不得编造价格、库存、工期、加价、尺寸或退换条件。缺少数据时明确无法确认并建议联系卖家。定制须回商城定制专区下单。引用事实如下："+facts);
        JsonNode history=body.path("context").path("history");
        if(history.isArray()) {
            if(history.size()>20)throw new AgentException(400,"INVALID_PARAMS","历史对话最多 20 条","context.history");
            for(JsonNode entry:history) {
                String role=entry.path("role").asText(),text=entry.path("content").asText();
                if(!Set.of("user","assistant").contains(role) || text.length()>2000)throw new AgentException(400,"INVALID_PARAMS","历史对话格式错误","context.history");
                messages.addObject().put("role",role).put("content",text);
            }
        }
        messages.addObject().put("role","user").put("content",question);
        try {
            var response=client.send(HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(9))
                .header("Authorization","Bearer "+apiKey).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(request.toString())).build(),HttpResponse.BodyHandlers.ofString());
            if(response.statusCode()!=200)throw new IllegalStateException("模型调用失败");
            String answer=json.readTree(response.body()).path("choices").path(0).path("message").path("content").asText();
            if(answer.isBlank())throw new IllegalStateException("模型返回空答案");
            if(question.matches("(?s).*(定制|刻字|印字|图案|刻印).*") && facts.path("可定制").asBoolean() && facts.hasNonNull("定制链接"))
                answer += "\n\n[进入商品定制]("+facts.path("定制链接").asText()+")";
            if(question.matches("(?s).*(售后|退货|退款|换货).*") && facts.hasNonNull("售后入口"))
                answer += "\n\n[查看订单并申请售后]("+facts.path("售后入口").asText()+")";
            ObjectNode result=json.createObjectNode().put("answer",answer);ArrayNode references=result.putArray("products");
            if(!productId.isBlank())references.add(productId);
            service.saveConversation(session,body,result);return result;
        } catch(InterruptedException error) {
            Thread.currentThread().interrupt();throw new AgentException(503,"INTERNAL_ERROR","答疑请求已中断，请重试","model");
        } catch(Exception error) {throw new AgentException(503,"INTERNAL_ERROR","商家智能体暂不可用，请稍后重试或联系卖家","model");}
    }
}
