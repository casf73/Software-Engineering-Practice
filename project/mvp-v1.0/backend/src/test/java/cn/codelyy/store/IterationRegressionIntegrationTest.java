package cn.codelyy.store;

import cn.codelyy.store.repository.*;
import cn.codelyy.store.service.PasswordHasher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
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
 * 前四轮跨轮交叉点回归测试（V6.0功能退役后，意向/口令码/队列/冻结相关用例标注 @Disabled 保留可追溯性）。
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

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #4、#6、#9）")
    @Test void rg01_updateContactKeepsPasscodePositionAndSnapshot() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #4-#5、#12）")
    @Test void rg02_frozenQueueAllowsContactAndCancel() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #4-#7、#11）")
    @Test void rg03_inTradeBuyerCannotEditOrCancelButWaitingBuyerCan() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #6-#7、#10）")
    @Test void rg04_voidAndRequeueHaveDifferentTokenAndQueueResults() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #3、#6、#8）")
    @Test void rg05_multiProductQueuesAreIsolatedOnDelist() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #7、#10-#11）")
    @Test void rg06_successWithRemainingStockKeepsProductOnSale() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #7、#10-#11）")
    @Test void rg07_lastItemSuccessDelistsAndFailsOtherWaitingIntents() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #2-#3、#6、#9）")
    @Test void rg08_legacyGuestIntentIsNotClaimedByCustomerAccount() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #9、#13、#18）")
    @Test void rg09_customerIntentOwnershipAndSellerQuery() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #9、#18）")
    @Test void rg10_intentSnapshotSurvivesProductRenameAndRepricing() {}

    // ---------------------------------------------------------------- RG-11

    @Test
    void rg11_sellerPasswordChangeOnlyInvalidatesSellerSession() throws Exception {
        Client a = register("regbuyer01", "13800000001");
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

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #11-#12）")
    @Test void rg12_frozenAndInTradeProductsRemainVisibleButRejectNewIntents() {}

    // ---------------------------------------------------------------- RG-13

    @Test
    void rg13_customerAndSellerLogoutDoNotClearEachOther() throws Exception {
        MockHttpSession shared = new MockHttpSession();
        assertEquals(200, call("POST", "/api/seller/login",
                body().put("username", "admin").put("password", "123456"), shared, 200).rawStatus());
        assertEquals(201, call("POST", "/api/customer/register",
                registerBody("regbuyer01", "13800000001"), shared, 201).rawStatus());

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
        Client a = register("regbuyer01", "13800000001");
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

    @Test
    void rg15_stockDeductsAtPaymentAndCancellationRestoresOnce() throws Exception {
        long product = createProduct("手绘书签", "12.00", 1);
        Client buyer = register("regbuyer01", "13800000001");
        long address = addAddress(buyer);
        setCart(buyer, product, 1);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-15", address, "WECHAT", product), buyer.session(), 201).body();
        long orderId = order.get("id").asLong();
        assertEquals("PENDING_PAYMENT", order.get("status").asText());
        assertEquals(1, productDetail(product).get("stock").asInt());

        JsonNode paid = pay(buyer, orderId, "SUCCESS");
        assertEquals("PAID", paid.get("status").asText());
        JsonNode sold = sellerProduct(product);
        assertEquals(0, sold.get("stock").asInt());
        assertEquals("DELISTED", sold.get("status").asText());

        JsonNode cancelled = call("POST", "/api/customer/shop-orders/" + orderId + "/cancel",
                null, buyer.session(), 200).body();
        assertEquals("CANCELLED", cancelled.get("status").asText());
        assertEquals(1, sellerProduct(product).get("stock").asInt());
        assertEquals("ON_SALE", productDetail(product).get("status").asText());
        assertDecimal("12.00", cancelled.get("payment").get("refundedAmount"));

        JsonNode repeated = call("POST", "/api/customer/shop-orders/" + orderId + "/cancel",
                null, buyer.session(), 200).body();
        assertEquals("CANCELLED", repeated.get("status").asText());
        assertEquals(1, sellerProduct(product).get("stock").asInt());
        assertDecimal("12.00", repeated.get("payment").get("refundedAmount"));
    }

    // ---------------------------------------------------------------- RG-16

    @Test
    void rg16_checkoutIdempotencyAndSingleStockDeduction() throws Exception {
        long wood = createProduct("手工木牌", "20.00", 3);
        long bookmark = createProduct("手绘书签", "12.00", 2);
        Client a = register("regbuyer01", "13800000001");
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
        Client a = register("regbuyer01", "13800000001");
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
        Client a = register("regbuyer01", "13800000001");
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

        Client a = register("regbuyer01", "13800000001");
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

    @Test
    void rg20_cartUsesCurrentPriceAndOrderSnapshotsUnitPrice() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001");
        long address = addAddress(a);
        setCart(a, product, 1);
        call("PUT", "/api/seller/products/" + product,
                body().put("name", "手工木牌").put("price", new BigDecimal("25.00")), seller, 200);

        JsonNode cart = call("GET", "/api/customer/cart", null, a.session(), 200).body();
        assertDecimal("25.00", cart.get(0).get("price"));
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-20", address, "CREDIT_CARD", product), a.session(), 201).body();
        assertDecimal("25.00", order.get("total"));
        assertDecimal("25.00", order.get("items").get(0).get("unitPrice"));
    }

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #23）")
    @Test void rg21_orderPurchasingLastItemEndsWaitingIntentQueue() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #7、#22）")
    @Test void rg22_intentSuccessReducesStockAndCartCheckoutRevalidates() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #23）")
    @Test void rg23_orderCancelRestoresStockButDoesNotReviveFailedIntent() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #12、#17）")
    @Test void rg24_frozenProductBlocksNewCartAddsAndCheckoutUntilUnfrozen() {}

    // ---------------------------------------------------------------- RG-25

    @Test
    void rg25_oldSellerSessionCannotAdvanceOrCancelOrderAfterPasswordChange() throws Exception {
        long product = createProduct("手工木牌", "20.00", 2);
        Client a = register("regbuyer01", "13800000001");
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

    @Test
    void rg26_endToEndOrderFulfillmentAndCancellationFlow() throws Exception {
        long wood = createProduct("手工木牌", "20.00", 3);
        long bookmark = createProduct("手绘书签", "12.00", 2);
        long cup = createProduct("陶瓷杯", "30.00", 5);
        Client b = register("regbuyer02", "13800000002");

        long address = addAddress(b);
        setCart(b, wood, 1);
        setCart(b, bookmark, 1);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-26", address, "ALIPAY", wood, bookmark), b.session(), 201).body();
        long orderId = order.get("id").asLong();
        pay(b, orderId, "SUCCESS");
        call("PUT", "/api/seller/shop-orders/" + orderId + "/status",
                body().put("status", "CONFIRMED"), seller, 200);
        call("PUT", "/api/seller/shop-orders/" + orderId + "/status",
                body().put("status", "PREPARED"), seller, 200);
        call("PUT", "/api/seller/shop-orders/" + orderId + "/shipment",
                body().put("carrier", "SF").put("trackingNumber", "SF1234567890"), seller, 200);
        JsonNode completed = call("PUT", "/api/seller/shop-orders/" + orderId + "/status",
                body().put("status", "COMPLETED"), seller, 200).body();
        assertEquals("COMPLETED", completed.get("status").asText());

        setCart(b, cup, 1);
        JsonNode secondOrder = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-26b", address, "WECHAT", cup), b.session(), 201).body();
        long secondId = secondOrder.get("id").asLong();
        pay(b, secondId, "SUCCESS");
        assertEquals(4, productDetail(cup).get("stock").asInt());
        JsonNode cancelled = call("POST", "/api/customer/shop-orders/" + secondId + "/cancel",
                null, b.session(), 200).body();
        assertEquals("CANCELLED", cancelled.get("status").asText());
        assertEquals(5, productDetail(cup).get("stock").asInt());

        assertEquals(2, productDetail(wood).get("stock").asInt());
        assertEquals(1, productDetail(bookmark).get("stock").asInt());
    }

    // ---------------------------------------------------------------- RG-27

    @Test
    void rg27_twoCustomersCannotSeeEachOthersData() throws Exception {
        long bookmark = createProduct("手绘书签", "12.00", 2);
        long cup = createProduct("陶瓷杯", "30.00", 5);
        Client a = register("regbuyer01", "13800000001");
        Client b = register("regbuyer02", "13800000002");
        long address = addAddress(a);
        setCart(a, bookmark, 1);
        setFavorite(a, cup);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-27", address, "ALIPAY", bookmark), a.session(), 201).body();
        long orderId = order.get("id").asLong();

        assertEquals(1, call("GET", "/api/customer/shop-orders?page=0&size=20",
                null, a.session(), 200).body().get("total").asInt());
        assertEquals(0, call("GET", "/api/customer/cart", null, a.session(), 200).body().size());
        assertEquals(1, call("GET", "/api/customer/favorites", null, a.session(), 200).body().size());

        assertEquals(0, call("GET", "/api/customer/shop-orders?page=0&size=20",
                null, b.session(), 200).body().get("total").asInt());
        assertEquals(0, call("GET", "/api/customer/cart", null, b.session(), 200).body().size());
        assertEquals(0, call("GET", "/api/customer/favorites", null, b.session(), 200).body().size());
        assertEquals(404, call("GET", "/api/customer/shop-orders/" + orderId,
                null, b.session(), 404).rawStatus());

        ApiResponse search = call("GET", "/api/seller/customers?q=regbuyer01&page=0&size=20",
                null, seller, 200);
        assertEquals(1, search.body().get("total").asInt());
        assertFalse(search.rawBody().contains("passwordHash"));
    }

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #2-#3、#20）")
    @Test void rg28_legacyDataWorksAlongsideNewFeatures() {}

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

    private Client register(String username, String phone) throws Exception {
        ApiResponse response = call("POST", "/api/customer/register",
                registerBody(username, phone), null, 201);
        return new Client(response.body().get("customer").get("id").asLong(), response.session());
    }

    private ObjectNode registerBody(String username, String phone) {
        return body().put("username", username).put("password", PASSWORD).put("phone", phone);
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

    private static int quantityOf(JsonNode cart, long productId) {
        for (JsonNode item : cart) if (item.get("productId").asLong() == productId) return item.get("quantity").asInt();
        return -1;
    }
}
