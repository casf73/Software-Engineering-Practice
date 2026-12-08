package cn.codelyy.store;

import cn.codelyy.store.domain.*;
import cn.codelyy.store.repository.*;
import cn.codelyy.store.service.PasswordHasher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/**
 * 前四轮跨轮交叉点回归测试。
 * 用例编号与 tests/在线购物系统前四轮回归测试用例.md 中的 RG-01～RG-28 一一对应。
 * 测试通过 HTTP 接口驱动，页面展示类断言以接口返回字段为准。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:acceptance-regression;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.upload-directory=target/regression-uploads"
})
@AutoConfigureMockMvc
class IterationRegressionIntegrationTest {
    private static final String PASSWORD = "BuyerTest1234";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired SellerAccountRepository accounts;
    @Autowired CustomerRepository customers;
    @Autowired ProductRepository products;
    @Autowired CategoryRepository categories;

    private MockHttpSession seller;

    @BeforeEach
    void reset() throws Exception {
        clearCommerce();
        jdbc.update("delete from customer_accounts");
        jdbc.update("delete from products");
        jdbc.update("delete from categories");
        var account = accounts.findById(1L).orElseThrow();
        account.setPasswordHash(PasswordHasher.hash("123456"));
        account.setSessionVersion(account.getSessionVersion() + 1);
        accounts.saveAndFlush(account);
        seller = loginSeller("123456", null);
    }

    private void clearCommerce() {
        jdbc.update("delete from after_sales_events");
        jdbc.update("delete from after_sales_images");
        jdbc.update("delete from after_sales_cases");
        jdbc.update("delete from shipping_addresses");
        jdbc.update("delete from shop_order_events");
        jdbc.update("delete from shop_order_lines");
        jdbc.update("delete from shop_orders");
        jdbc.update("delete from shopping_entries");
    }

    // ---------------------------------------------------------------- RG-01


    // ---------------------------------------------------------------- RG-02


    // ---------------------------------------------------------------- RG-03


    // ---------------------------------------------------------------- RG-04


    // ---------------------------------------------------------------- RG-05


    // ---------------------------------------------------------------- RG-06


    // ---------------------------------------------------------------- RG-07


    // ---------------------------------------------------------------- RG-08


    // ---------------------------------------------------------------- RG-09


    // ---------------------------------------------------------------- RG-10


    // ---------------------------------------------------------------- RG-11

    @Test
    void rg11_sellerPasswordChangeOnlyInvalidatesSellerSession() throws Exception {
        Client a = register("regbuyer01", "13800000001", "学校南门");
        assertEquals(204, call("PUT", "/api/seller/password",
                body().put("currentPassword", "123456").put("newPassword", "AdminNew123"),
                seller, 204).rawStatus());

        assertEquals(401, call("GET", "/api/seller/products?page=0&size=20",
                null, seller, 401).rawStatus());
        assertEquals(200, call("GET", "/api/customer/session", null, a.session(), 200).rawStatus());
        assertEquals(401, call("POST", "/api/seller/login",
                body().put("username", "admin").put("password", "123456"), null, 401).rawStatus());
        assertEquals(200, call("POST", "/api/seller/login",
                body().put("username", "admin").put("password", "AdminNew123"), null, 200).rawStatus());
    }

    // ---------------------------------------------------------------- RG-12


    // ---------------------------------------------------------------- RG-13

    @Test
    void rg13_customerAndSellerLogoutDoNotClearEachOther() throws Exception {
        MockHttpSession shared = new MockHttpSession();
        assertEquals(200, call("POST", "/api/seller/login",
                body().put("username", "admin").put("password", "123456"), shared, 200).rawStatus());
        assertEquals(201, call("POST", "/api/customer/register",
                registerBody("regbuyer01", "13800000001", "学校南门"), shared, 201).rawStatus());

        assertEquals(204, call("POST", "/api/customer/logout", null, shared, 204).rawStatus());
        assertEquals(true, call("GET", "/api/seller/session", null, shared, 200).body().get("authenticated").asBoolean());
        assertEquals(false, call("GET", "/api/customer/session", null, shared, 200).body().get("authenticated").asBoolean());

        assertEquals(200, call("POST", "/api/customer/login",
                body().put("username", "regbuyer01").put("password", PASSWORD), shared, 200).rawStatus());
        assertEquals(204, call("POST", "/api/seller/logout", null, shared, 204).rawStatus());
        assertEquals(false, call("GET", "/api/seller/session", null, shared, 200).body().get("authenticated").asBoolean());
        assertEquals(true, call("GET", "/api/customer/session", null, shared, 200).body().get("authenticated").asBoolean());
    }

    // ---------------------------------------------------------------- RG-14

    @Test
    void rg14_overStockFailsWholeCheckoutWithoutSideEffects() throws Exception {
        long wood = createProduct("手工木牌", "20.00", 3);
        long bookmark = createProduct("手绘书签", "12.00", 1);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        long address = addAddress(a);
        setCart(a, wood, 4);
        setCart(a, bookmark, 1);

        assertEquals(409, call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-14", address, "ALIPAY", wood, bookmark), a.session(), 409).rawStatus());
        JsonNode cart = call("GET", "/api/customer/cart", null, a.session(), 200).body();
        assertEquals(2, cart.size());
        assertEquals(4, quantityOf(cart, wood));
        assertEquals(1, quantityOf(cart, bookmark));
        assertEquals(3, productDetail(wood).get("stock").asInt());
        assertEquals(1, productDetail(bookmark).get("stock").asInt());
        assertEquals(0, call("GET", "/api/customer/shop-orders?page=0&size=20",
                null, a.session(), 200).body().get("total").asInt());

        setCart(a, wood, 3);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-14b", address, "ALIPAY", wood, bookmark), a.session(), 201).body();
        assertEquals("PENDING_PAYMENT", order.get("status").asText());
        assertEquals(2, order.get("items").size());
    }

    // ---------------------------------------------------------------- RG-15


    // ---------------------------------------------------------------- RG-16

    @Test
    void rg16_checkoutIdempotencyAndSingleStockDeduction() throws Exception {
        long wood = createProduct("手工木牌", "20.00", 3);
        long bookmark = createProduct("手绘书签", "12.00", 2);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        long address = addAddress(a);
        setCart(a, wood, 1);

        JsonNode first = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-16", address, "BANK_CARD", wood), a.session(), 201).body();
        long orderId = first.get("id").asLong();
        JsonNode replayed = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-16", address, "BANK_CARD", wood), a.session(), 201).body();
        assertEquals(orderId, replayed.get("id").asLong());
        assertEquals(1, call("GET", "/api/customer/shop-orders?page=0&size=20",
                null, a.session(), 200).body().get("total").asInt());
        assertEquals(3, productDetail(wood).get("stock").asInt());

        setCart(a, wood, 1);
        setCart(a, bookmark, 1);
        assertEquals(409, call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-16", address, "BANK_CARD", wood, bookmark), a.session(), 409).rawStatus());
        assertEquals(1, call("GET", "/api/customer/shop-orders?page=0&size=20",
                null, a.session(), 200).body().get("total").asInt());

        pay(a, orderId, "SUCCESS");
        assertEquals(2, productDetail(wood).get("stock").asInt());
        assertEquals(2, productDetail(bookmark).get("stock").asInt());
    }

    // ---------------------------------------------------------------- RG-17

    @Test
    void rg17_multiLineCancelRestoresOriginalQuantitiesOnlyOnce() throws Exception {
        long wood = createProduct("手工木牌", "20.00", 3);
        long bookmark = createProduct("手绘书签", "12.00", 2);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        long address = addAddress(a);
        setCart(a, wood, 2);
        setCart(a, bookmark, 1);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-17", address, "ALIPAY", wood, bookmark), a.session(), 201).body();
        long orderId = order.get("id").asLong();
        pay(a, orderId, "SUCCESS");
        assertEquals(1, productDetail(wood).get("stock").asInt());
        assertEquals(1, productDetail(bookmark).get("stock").asInt());

        JsonNode cancelled = call("POST", "/api/customer/shop-orders/" + orderId + "/cancel",
                null, a.session(), 200).body();
        assertEquals("CANCELLED", cancelled.get("status").asText());
        assertEquals(3, productDetail(wood).get("stock").asInt());
        assertEquals(2, productDetail(bookmark).get("stock").asInt());
        assertDecimal("52.00", cancelled.get("payment").get("refundedAmount"));

        call("POST", "/api/customer/shop-orders/" + orderId + "/cancel", null, a.session(), 200);
        assertEquals(3, productDetail(wood).get("stock").asInt());
        assertEquals(2, productDetail(bookmark).get("stock").asInt());
        long cancelEvents = 0;
        for (JsonNode event : cancelled.get("timeline")) if ("CANCELLED".equals(event.get("status").asText())) cancelEvents++;
        assertEquals(1, cancelEvents);
    }

    // ---------------------------------------------------------------- RG-18

    @Test
    void rg18_delistedProductRemainsInCartAndFavoritesButCannotCheckout() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        long address = addAddress(a);
        setFavorite(a, product);
        setCart(a, product, 1);
        call("POST", "/api/seller/products/" + product + "/delist", null, seller, 204);

        JsonNode favorites = call("GET", "/api/customer/favorites", null, a.session(), 200).body();
        assertEquals(1, favorites.size());
        assertEquals("DELISTED", favorites.get(0).get("status").asText());
        JsonNode cart = call("GET", "/api/customer/cart", null, a.session(), 200).body();
        assertEquals(1, cart.size());
        assertEquals("DELISTED", cart.get(0).get("status").asText());

        assertEquals(409, call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-18", address, "ALIPAY", product), a.session(), 409).rawStatus());
        call("DELETE", "/api/customer/cart/" + product, null, a.session(), 204);
        assertEquals(409, call("PUT", "/api/customer/cart/" + product,
                body().put("quantity", 1), a.session(), 409).rawStatus());
        assertEquals(0, call("GET", "/api/customer/shop-orders?page=0&size=20",
                null, a.session(), 200).body().get("total").asInt());
        assertEquals(3, sellerProduct(product).get("stock").asInt());
    }

    // ---------------------------------------------------------------- RG-19

    @Test
    void rg19_multipleImagesRichTextAndThumbnailBoundaries() throws Exception {
        List<String> nine = List.of("/uploads/a1.png", "/uploads/a2.png", "/uploads/a3.png",
                "/uploads/a4.png", "/uploads/a5.png", "/uploads/a6.png",
                "/uploads/a7.png", "/uploads/a8.png", "/uploads/a9.png");
        String description = "<h2>标题</h2><p><strong>粗体</strong></p><ul><li>列表</li></ul><script>alert(1)</script>";
        long product = createProduct("手工木牌", "20.00", 3, description, nine, null);

        JsonNode detail = productDetail(product);
        assertEquals(9, detail.get("images").size());
        assertEquals("/uploads/a1.png", detail.get("images").get(0).asText());
        assertEquals("/uploads/a9.png", detail.get("images").get(8).asText());
        assertFalse(detail.get("description").asText().contains("<script"));
        assertTrue(detail.get("description").asText().contains("<ul>"));
        assertTrue(detail.get("description").asText().contains("列表"));

        Client a = register("regbuyer01", "13800000001", "学校南门");
        setCart(a, product, 1);
        setFavorite(a, product);
        assertEquals("/uploads/a1.png", call("GET", "/api/customer/cart", null, a.session(), 200)
                .body().get(0).get("thumbnailUrl").asText());
        assertEquals("/uploads/a1.png", call("GET", "/api/customer/favorites", null, a.session(), 200)
                .body().get(0).get("thumbnailUrl").asText());

        List<String> ten = java.util.stream.Stream.concat(nine.stream(), java.util.stream.Stream.of("/uploads/a10.png")).toList();
        ObjectNode body = body().put("name", "手工木牌").put("price", new BigDecimal("20.00"));
        ArrayNode images = body.putArray("images");
        ten.forEach(images::add);
        assertEquals(400, call("PUT", "/api/seller/products/" + product, body, seller, 400).rawStatus());
    }

    // ---------------------------------------------------------------- RG-20


    // ---------------------------------------------------------------- RG-21


    // ---------------------------------------------------------------- RG-22


    // ---------------------------------------------------------------- RG-23


    // ---------------------------------------------------------------- RG-24


    // ---------------------------------------------------------------- RG-25

    @Test
    void rg25_oldSellerSessionCannotAdvanceOrCancelOrderAfterPasswordChange() throws Exception {
        long product = createProduct("手工木牌", "20.00", 2);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        long address = addAddress(a);
        setCart(a, product, 1);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-25", address, "ALIPAY", product), a.session(), 201).body();
        long orderId = order.get("id").asLong();
        pay(a, orderId, "SUCCESS");

        MockHttpSession second = loginSeller("123456", null);
        assertEquals(204, call("PUT", "/api/seller/password",
                body().put("currentPassword", "123456").put("newPassword", "AdminNew123"),
                second, 204).rawStatus());
        assertEquals(401, call("PUT", "/api/seller/shop-orders/" + orderId + "/status",
                body().put("status", "CONFIRMED"), seller, 401).rawStatus());
        assertEquals("PAID", call("GET", "/api/customer/shop-orders/" + orderId,
                null, a.session(), 200).body().get("status").asText());

        MockHttpSession fresh = loginSeller("AdminNew123", null);
        JsonNode advanced = call("PUT", "/api/seller/shop-orders/" + orderId + "/status",
                body().put("status", "CONFIRMED"), fresh, 200).body();
        assertEquals("CONFIRMED", advanced.get("status").asText());
    }

    // ---------------------------------------------------------------- RG-26


    // ---------------------------------------------------------------- RG-27


    // ---------------------------------------------------------------- RG-28


    // ---------------------------------------------------------------- helpers

    private record Client(long id, MockHttpSession session) {}

    private record ApiResponse(int rawStatus, String rawBody, JsonNode body, MockHttpSession session) {}

    private ApiResponse call(String method, String path, Object payload, MockHttpSession session, int expected) throws Exception {
        MockHttpServletRequestBuilder builder = switch (method) {
            case "GET" -> get(path);
            case "POST" -> post(path);
            case "PUT" -> put(path);
            case "DELETE" -> delete(path);
            default -> throw new IllegalArgumentException(method);
        };
        if (session != null) builder.session(session);
        if (payload != null) {
            builder.contentType(MediaType.APPLICATION_JSON)
                    .content(payload instanceof String text ? text : json.writeValueAsString(payload));
        }
        MvcResult result = mvc.perform(builder).andReturn();
        int status = result.getResponse().getStatus();
        String raw = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(expected, status, () -> path + " 实际返回 " + status + " " + raw);
        JsonNode parsed = raw.isBlank() ? json.nullNode() : json.readTree(raw);
        return new ApiResponse(status, raw, parsed, (MockHttpSession) result.getRequest().getSession(false));
    }

    private MockHttpSession loginSeller(String password, MockHttpSession session) throws Exception {
        return call("POST", "/api/seller/login",
                body().put("username", "admin").put("password", password), session, 200).session();
    }

    private Client register(String username, String phone, String location) throws Exception {
        ApiResponse response = call("POST", "/api/customer/register",
                registerBody(username, phone, location), null, 201);
        return new Client(response.body().get("customer").get("id").asLong(), response.session());
    }

    private ObjectNode registerBody(String username, String phone, String location) {
        return body().put("username", username).put("password", PASSWORD)
                .put("phone", phone);
    }

    private long createProduct(String name, String price, int stock) throws Exception {
        return createProduct(name, price, stock, null, List.of(), null);
    }

    private long createProduct(String name, String price, int stock, String description,
                               List<String> images, Long categoryId) throws Exception {
        ObjectNode payload = body().put("name", name).put("price", new BigDecimal(price)).put("stock", stock);
        if (description != null) payload.put("description", description);
        if (!images.isEmpty()) {
            ArrayNode array = payload.putArray("images");
            images.forEach(array::add);
        }
        if (categoryId != null) payload.put("categoryId", categoryId);
        return call("POST", "/api/seller/products", payload, seller, 201).body().get("id").asLong();
    }

    private long createCategory(String name, Long parentId) throws Exception {
        ObjectNode payload = body().put("name", name);
        if (parentId != null) payload.put("parentId", parentId);
        return call("POST", "/api/seller/categories", payload, seller, 201).body().get("id").asLong();
    }

    private long addAddress(Client client) throws Exception {
        ObjectNode payload = body().put("recipient", "客户").put("phone", "13800000001")
                .put("region", "浙江省杭州市").put("detail", "学府路 10 号").put("primary", true);
        return call("POST", "/api/customer/addresses", payload, client.session(), 201).body().get("id").asLong();
    }

    private void setCart(Client client, long product, int quantity) throws Exception {
        call("PUT", "/api/customer/cart/" + product, body().put("quantity", quantity), client.session(), 200);
    }

    private void setFavorite(Client client, long product) throws Exception {
        call("PUT", "/api/customer/favorites/" + product, null, client.session(), 204);
    }









    private JsonNode productDetail(long product) throws Exception {
        return call("GET", "/api/public/products/" + product, null, null, 200).body();
    }

    private JsonNode sellerProduct(long product) throws Exception {
        JsonNode page = call("GET", "/api/seller/products?page=0&size=100", null, seller, 200).body();
        for (JsonNode item : page.get("items")) if (item.get("id").asLong() == product) return item;
        fail("卖家商品列表中没有商品 " + product);
        return null;
    }

    private JsonNode publicCatalog(String query) throws Exception {
        MvcResult result = mvc.perform(get("/api/public/products")
                .param("q", query).param("page", "0").param("size", "50")).andReturn();
        assertEquals(200, result.getResponse().getStatus(),
                () -> "商品列表返回 " + result.getResponse().getStatus());
        return json.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private ObjectNode checkoutBody(String requestId, long addressId, String channel, long... productIds) {
        ObjectNode payload = body().put("requestId", requestId).put("addressId", addressId).put("channel", channel);
        ArrayNode ids = payload.putArray("productIds");
        for (long id : productIds) ids.add(id);
        return payload;
    }

    private JsonNode pay(Client client, long orderId, String result) throws Exception {
        return call("POST", "/api/customer/shop-orders/" + orderId + "/payment",
                body().put("result", result), client.session(), 200).body();
    }

    private ObjectNode body() { return json.createObjectNode(); }

    private static void assertDecimal(String expected, JsonNode actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual.decimalValue()),
                () -> "金额应为 " + expected + "，实际 " + actual.asText());
    }

    private static boolean containsId(JsonNode page, long id) {
        for (JsonNode item : page.get("items")) if (item.get("id").asLong() == id) return true;
        return false;
    }

    private static int quantityOf(JsonNode cart, long productId) {
        for (JsonNode item : cart) if (item.get("productId").asLong() == productId) return item.get("quantity").asInt();
        return -1;
    }
}
