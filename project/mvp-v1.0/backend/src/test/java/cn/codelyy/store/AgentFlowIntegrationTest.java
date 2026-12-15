package cn.codelyy.store;

import cn.codelyy.store.agent.AgentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:agent-flow;DB_CLOSE_DELAY=-1","spring.jpa.hibernate.ddl-auto=create-drop","app.upload-directory=target/agent-flow-uploads"})
class AgentFlowIntegrationTest extends FixtureTestSupport {
    @Autowired AgentService agent;
    @Autowired JdbcTemplate jdbc;
    MockHttpSession seller;
    String key;
    long productId;
    @BeforeEach void prepareAgent() throws Exception {
        seller=(MockHttpSession)mvc.perform(post("/api/seller/login").contentType("application/json")
            .content("{\"username\":\"admin\",\"password\":\"123456\"}")).andExpect(status().isOk()).andReturn().getRequest().getSession(false);
        JsonNode product=call(post("/api/seller/products").session(seller),"{\"name\":\"木牌\",\"price\":68,\"stock\":2}",201);
        productId=product.path("id").asLong();
        ObjectNode config=agent.settings();config.put("baseUrl","https://shop.example.com");agent.saveSettings(config);
        key=agent.settings().path("apiKey").asText();
        ObjectNode info=mapper.createObjectNode().put("sku","WOOD-01").put("description","榉木木牌");
        info.putObject("attributes").put("材质","榉木");info.putArray("images").add("https://images.example.com/wood.jpg");agent.saveInformation(productId,info);
    }
    @AfterEach void cleanAgent() {
        jdbc.update("delete from after_sales_events");jdbc.update("delete from after_sales_images");jdbc.update("delete from after_sales_cases");
        jdbc.update("delete from shop_order_events");jdbc.update("delete from shop_order_lines");jdbc.update("delete from shop_orders");
        jdbc.update("delete from shipping_addresses");jdbc.update("delete from shopping_entries");jdbc.update("delete from agent_records");
    }
    JsonNode call(MockHttpServletRequestBuilder request,String body,int expected)throws Exception {
        var result=mvc.perform(request.contentType("application/json").content(body)).andReturn();
        assertEquals(expected,result.getResponse().getStatus(),result.getResponse().getContentAsString());
        String response=result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return response.isBlank()?mapper.nullNode():mapper.readTree(response);
    }
    MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return request.header("Authorization","Bearer "+key).header("API-Version","2026-11-19");
    }
    JsonNode postAgent(String path,String body,String idempotency,int expected)throws Exception {
        return call(auth(post(path)).header("Idempotency-Key",idempotency),body,expected);
    }
    String key(){return UUID.randomUUID().toString();}
    String lines(int quantity){return "{\"line_items\":[{\"id\":\""+productId+"\",\"quantity\":"+quantity+"}],\"buyer\":{\"email\":\"buyer@example.com\"}}";}
    @Test void feedAuthenticationVersionAndCartReplacementDoNotReserveStock()throws Exception {
        mvc.perform(get("/api/agent/feed")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/agent/feed").header("Authorization","Bearer "+key)).andExpect(status().isBadRequest());
        JsonNode feed=call(auth(get("/api/agent/feed")),"",200);assertEquals(6800,feed.path("products").get(0).path("price").asInt());
        String cart=postAgent("/carts",lines(100),key(),201).path("id").asText();
        JsonNode changed=call(auth(put("/carts/"+cart)),lines(1),200);assertEquals(1,changed.path("line_items").size());
        assertEquals(2,products.findById(productId).orElseThrow().getStock());
        postAgent("/carts/"+cart+"/cancel","{}",key(),200);
        mvc.perform(auth(get("/carts/"+cart))).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CART_NOT_FOUND"));
    }
    @Test void completeIsIdempotentAndBuyerClaimsAddsAddressPaysWithoutSecondDeduction()throws Exception {
        String session=postAgent("/checkout_sessions",lines(1),key(),201).path("id").asText();
        String completionKey=key();String path="/checkout_sessions/"+session+"/complete";
        String completionBody="{\"buyer\":{\"id\":\"buyer-01\",\"name\":\"买家\"}}";
        JsonNode completed=postAgent(path,completionBody,completionKey,200);long orderId=completed.path("order").path("id").asLong();
        mvc.perform(auth(post(path)).header("Idempotency-Key",completionKey).contentType("application/json").content(completionBody))
            .andExpect(status().isOk()).andExpect(header().string("Idempotent-Replayed","true"));
        assertEquals(1,jdbc.queryForObject("select count(*) from shop_orders",Integer.class));
        assertEquals(1,products.findById(productId).orElseThrow().getStock());
        postAgent(path,"{\"other\":true}",completionKey,409);
        var claim=mvc.perform(post("/api/customer/claim").contentType("application/json")
            .content("{\"orderId\":"+orderId+",\"email\":\"buyer@example.com\",\"password\":\"Buyer1234\"}"))
            .andExpect(status().isOk()).andReturn();
        MockHttpSession buyer=(MockHttpSession)claim.getRequest().getSession(false);
        call(post("/api/customer/shop-orders/"+orderId+"/payment").session(buyer),"{\"result\":\"SUCCESS\",\"channel\":\"ALIPAY\"}",409);
        long address=call(post("/api/customer/addresses").session(buyer),"{\"recipient\":\"买家\",\"phone\":\"13800138000\",\"region\":\"江苏南京\",\"detail\":\"测试路1号\",\"primary\":true}",201).path("id").asLong();
        call(put("/api/customer/shop-orders/"+orderId+"/address").session(buyer),"{\"addressId\":"+address+"}",200);
        for(int i=0;i<2;i++)call(post("/api/customer/shop-orders/"+orderId+"/payment").session(buyer),"{\"result\":\"SUCCESS\",\"channel\":\"ALIPAY\"}",200);
        assertEquals(1,products.findById(productId).orElseThrow().getStock());
        for(int i=0;i<2;i++)call(post("/api/customer/shop-orders/"+orderId+"/cancel").session(buyer),"{}",200);
        assertEquals(2,products.findById(productId).orElseThrow().getStock());
    }
    @Test void insufficientStockIsAtomicAndUnpaidExpiryRestoresExactlyOnce()throws Exception {
        String session=postAgent("/checkout_sessions",lines(3),key(),201).path("id").asText();
        JsonNode failure=postAgent("/checkout_sessions/"+session+"/complete","{}",key(),409);
        assertEquals("STOCK_NOT_ENOUGH",failure.path("code").asText());
        assertEquals(0,jdbc.queryForObject("select count(*) from shop_orders",Integer.class));
        String second=postAgent("/checkout_sessions",lines(2),key(),201).path("id").asText();
        long order=postAgent("/checkout_sessions/"+second+"/complete","{}",key(),200).path("order").path("id").asLong();
        assertEquals(0,products.findById(productId).orElseThrow().getStock());
        jdbc.update("update shop_orders set created_at=? where id=?",java.time.LocalDateTime.now().minusHours(25),order);
        commerce().expirePendingOrders();commerce().expirePendingOrders();
        assertEquals(2,products.findById(productId).orElseThrow().getStock());
        assertEquals("completed",call(auth(get("/checkout_sessions/"+second)),"",200).path("status").asText());
    }
    @Test void concurrentCompletionsShareOneOrderAndRejectInvalidQuantities() throws Exception {
        String session=postAgent("/checkout_sessions",lines(1),key(),201).path("id").asText();
        String path="/checkout_sessions/"+session+"/complete", completionKey=key();
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(()->postAgent(path,"{}",completionKey,200));
            var second=pool.submit(()->postAgent(path,"{}",completionKey,200));
            assertEquals(first.get(20,java.util.concurrent.TimeUnit.SECONDS).path("order").path("id"),
                second.get(20,java.util.concurrent.TimeUnit.SECONDS).path("order").path("id"));
        } finally { pool.shutdownNow(); }
        assertEquals(1,jdbc.queryForObject("select count(*) from shop_orders",Integer.class));
        assertEquals(1,products.findById(productId).orElseThrow().getStock());
        postAgent("/carts",lines(0),key(),400);
        postAgent("/carts",lines(1).replace("\"quantity\":1","\"quantity\":1.5"),key(),400);
        mvc.perform(auth(post("/carts")).contentType("application/json").content("{}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.param").value("Idempotency-Key"));
    }
    @Test void wrongEmailCannotClaimAndCancellationOfCompletedSessionIsRejected() throws Exception {
        String session=postAgent("/checkout_sessions",lines(1),key(),201).path("id").asText();
        long order=postAgent("/checkout_sessions/"+session+"/complete","{}",key(),200).path("order").path("id").asLong();
        call(post("/api/customer/claim"),"{\"orderId\":"+order+",\"email\":\"wrong@example.com\",\"password\":\"Buyer1234\"}",404);
        postAgent("/checkout_sessions/"+session+"/cancel","{}",key(),405);
        assertEquals(1,products.findById(productId).orElseThrow().getStock());
    }
    @Test void keyRotationRevokesOldKeyAndSellerConfigurationRequiresLogin() throws Exception {
        mvc.perform(get("/api/seller/agent/settings")).andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/.well-known/acp.json"))).andExpect(status().isOk())
            .andExpect(jsonPath("$.versions[0]").value("2026-11-19"));
        String oldKey = key;
        key = call(post("/api/seller/agent/key").session(seller), "{}", 200).path("apiKey").asText();
        assertNotEquals(oldKey, key);
        mvc.perform(get("/api/agent/feed").header("Authorization", "Bearer " + oldKey)
            .header("API-Version", "2026-11-19")).andExpect(status().isUnauthorized());
        mvc.perform(auth(get("/api/agent/feed"))).andExpect(status().isOk());
    }
    @Test void competingSessionsCannotOversellAndOnlyOneOrderIsCreated() throws Exception {
        String first = postAgent("/checkout_sessions", lines(2), key(), 201).path("id").asText();
        String second = postAgent("/checkout_sessions", lines(2), key(), 201).path("id").asText();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var start = new java.util.concurrent.CountDownLatch(1);
            java.util.List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
            for (String session : java.util.List.of(first, second)) results.add(pool.submit(() -> {
                start.await();
                return mvc.perform(auth(post("/checkout_sessions/" + session + "/complete"))
                    .header("Idempotency-Key", key()).contentType("application/json").content("{}"))
                    .andReturn().getResponse().getStatus();
            }));
            start.countDown();
            var statuses = new java.util.ArrayList<Integer>();
            for (var result : results) statuses.add(result.get(20, java.util.concurrent.TimeUnit.SECONDS));
            statuses.sort(Integer::compareTo);
            assertEquals(java.util.List.of(200, 409), statuses);
        } finally { pool.shutdownNow(); }
        assertEquals(1, jdbc.queryForObject("select count(*) from shop_orders", Integer.class));
        assertEquals(0, products.findById(productId).orElseThrow().getStock());
    }
    @Test void feedReturnsPlainTextAndRejectsPrivateImageUrls() throws Exception {
        ObjectNode info = mapper.createObjectNode().put("description", "&lt;b&gt;木牌&lt;/b&gt;");
        info.putObject("attributes").putArray("材质").add("榉木").add("胡桃木");
        info.putArray("images").add("https://images.example.com/wood.jpg");
        call(put("/api/seller/products/" + productId + "/agent-information").session(seller), info.toString(), 200);
        JsonNode product = call(auth(get("/api/agent/feed")), "", 200).path("products").get(0);
        assertEquals("木牌", product.path("description").asText());
        assertEquals(2, product.path("attributes").path("材质").size());
        info.withArray("images").removeAll().add("https://127.0.0.1/private.jpg");
        call(put("/api/seller/products/" + productId + "/agent-information").session(seller), info.toString(), 400);
    }
    @Autowired cn.codelyy.store.commerce.CommerceService commerce;
    cn.codelyy.store.commerce.CommerceService commerce(){return commerce;}
}
