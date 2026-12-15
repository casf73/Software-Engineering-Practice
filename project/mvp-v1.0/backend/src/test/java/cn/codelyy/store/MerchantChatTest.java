package cn.codelyy.store;

import cn.codelyy.store.agent.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MerchantChatTest {
    private final ObjectMapper json=new ObjectMapper();
    @Test void forwardsRealFactsAndHistoryAndReturnsModelAnswer() throws Exception {
        AgentService service=mock(AgentService.class);
        when(service.chatFacts("1")).thenReturn(json.createObjectNode().put("商品","木牌").put("库存",2));
        var requestBody=new AtomicReference<String>();
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/chat",exchange->{
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            byte[] response="{\"choices\":[{\"message\":{\"content\":\"规格尚未记录，请联系卖家确认。\"}}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","application/json");
            exchange.sendResponseHeaders(200,response.length);exchange.getResponseBody().write(response);exchange.close();
        });
        server.start();
        try {
            MerchantChat chat=new MerchantChat(service,json,"test-key","http://127.0.0.1:"+server.getAddress().getPort()+"/chat","glm-4-flash-250414");
            var body=json.createObjectNode().put("session_id","session1").put("question","尺寸是多少？");
            body.putObject("context").put("product_id","1").putArray("history").addObject().put("role","user").put("content","我想买木牌");
            var answer=chat.ask(body);
            assertEquals("规格尚未记录，请联系卖家确认。",answer.path("answer").asText());
            assertEquals("1",answer.path("products").get(0).asText());
            var sent=json.readTree(requestBody.get());
            assertEquals("glm-4-flash-250414",sent.path("model").asText());
            assertFalse(sent.path("stream").asBoolean());
            assertEquals(512,sent.path("max_tokens").asInt());
            assertTrue(sent.path("messages").get(0).path("content").asText().contains("木牌"));
            assertEquals("我想买木牌",sent.path("messages").get(1).path("content").asText());
            verify(service).saveConversation(eq("session1"),eq(body),eq(answer));
        } finally {server.stop(0);}
    }
    @Test void missingKeyFailsClearlyInsteadOfInventingAnAnswer() {
        MerchantChat chat=new MerchantChat(mock(AgentService.class),json,"","https://open.bigmodel.cn/api/paas/v4/chat/completions","glm-4-flash-250414");
        AgentException error=assertThrows(AgentException.class,()->chat.ask(json.createObjectNode().put("session_id","s1").put("question","能定制吗？")));
        assertEquals(503,error.status);assertTrue(error.getMessage().contains("密钥"));
    }
}
