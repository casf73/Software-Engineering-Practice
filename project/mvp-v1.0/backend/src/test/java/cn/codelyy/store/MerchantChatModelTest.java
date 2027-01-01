package cn.codelyy.store;

import cn.codelyy.store.agent.AgentException;
import cn.codelyy.store.agent.AgentService;
import cn.codelyy.store.agent.MerchantChat;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MerchantChatModelTest {
    private final ObjectMapper json = new ObjectMapper();
    @Test void returnsOnlyFinalAnswerAndUsesConfiguredModel() throws Exception {
        AtomicReference<String> sent = new AtomicReference<>();
        HttpServer upstream = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        upstream.createContext("/", exchange -> {
            sent.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            byte[] response="{\"choices\":[{\"message\":{\"content\":\"<think>hidden</think>可以在页面设计文字。\"}}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","application/json; charset=utf-8"); exchange.sendResponseHeaders(200,response.length); exchange.getResponseBody().write(response); exchange.close();
        }); upstream.start();
        try {
            AgentService service=mock(AgentService.class); when(service.chatFacts("97")).thenReturn(json.createObjectNode());
            MerchantChat chat=new MerchantChat(service,json,"test-key","http://127.0.0.1:"+upstream.getAddress().getPort()+"/","glm-z1-flash");
            ObjectNode body=json.createObjectNode().put("session_id","test-session").put("question","这个商品支持什么？");body.putObject("context").put("product_id","97");
            ObjectNode result=chat.ask(body);
            assertEquals("可以在页面设计文字。",result.path("answer").asText());
            assertEquals("97",result.path("products").get(0).asText());
            assertEquals("glm-z1-flash",json.readTree(sent.get()).path("model").asText());
        } finally { upstream.stop(0); }
    }
    @Test void deepseekUsesNonThinkingMode() throws Exception {
        AtomicReference<String> sent=new AtomicReference<>();
        HttpServer upstream=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        upstream.createContext("/",e->{sent.set(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));byte[] response="{\"choices\":[{\"message\":{\"content\":\"可以查看商品详情。\"}}]}".getBytes(StandardCharsets.UTF_8);e.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");e.sendResponseHeaders(200,response.length);e.getResponseBody().write(response);e.close();});upstream.start();
        try {
            AgentService service=mock(AgentService.class);when(service.chatFacts("")).thenReturn(json.createObjectNode());
            MerchantChat chat=new MerchantChat(service,json,"test-key","http://127.0.0.1:"+upstream.getAddress().getPort()+"/","deepseek-flash");
            ObjectNode result=chat.ask(json.createObjectNode().put("session_id","test").put("question","咨询商品"));
            assertEquals("可以查看商品详情。",result.path("answer").asText());
            JsonNode request=json.readTree(sent.get());assertEquals("deepseek-flash",request.path("model").asText());assertEquals("disabled",request.path("thinking").path("type").asText());
        } finally {upstream.stop(0);}
    }
    @Test void reportsModelBusyOnRateLimit() throws Exception {
        HttpServer upstream=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        upstream.createContext("/",e->{e.getRequestBody().readAllBytes();e.sendResponseHeaders(429,-1);e.close();});upstream.start();
        try {
            AgentService service=mock(AgentService.class);when(service.chatFacts("")).thenReturn(json.createObjectNode());
            MerchantChat chat=new MerchantChat(service,json,"test-key","http://127.0.0.1:"+upstream.getAddress().getPort()+"/","glm-z1-flash");
            ObjectNode body=json.createObjectNode().put("session_id","test").put("question","咨询商品");
            AgentException error=assertThrows(AgentException.class,()->chat.ask(body));
            assertTrue(error.getMessage().contains("繁忙"));
        } finally { upstream.stop(0); }
    }
    @Test void rateLimitUsesRecordedProductDetailsWithoutInventing() throws Exception {
        HttpServer upstream=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        upstream.createContext("/",e->{e.getRequestBody().readAllBytes();e.sendResponseHeaders(429,-1);e.close();});upstream.start();
        try {
            AgentService service=mock(AgentService.class);ObjectNode facts=json.createObjectNode().put("商品","测试键盘");
            facts.putObject("智能体信息").putObject("attributes").put("连接方式","未登记，请联系商家确认。");
            when(service.chatFacts("103")).thenReturn(facts);
            MerchantChat chat=new MerchantChat(service,json,"test-key","http://127.0.0.1:"+upstream.getAddress().getPort()+"/","glm-z1-flash");
            ObjectNode body=json.createObjectNode().put("session_id","test").put("question","这款键盘的连接方式是什么？");body.putObject("context").put("product_id","103");
            ObjectNode result=chat.ask(body);
            assertTrue(result.path("answer").asText().contains("未登记"));
            assertTrue(result.path("answer").asText().contains("模型服务暂时繁忙"));
            assertEquals("103",result.path("products").get(0).asText());
        } finally { upstream.stop(0); }
    }
}
