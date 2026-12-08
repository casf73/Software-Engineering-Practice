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
    @Autowired IntentRepository intents;
    @Autowired CategoryRepository categories;

    private MockHttpSession seller;

    @BeforeEach
    void reset() throws Exception {
        clearCommerce();
        jdbc.update("delete from purchase_intents");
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

    @Test
    void rg01_updateContactKeepsPasscodePositionAndSnapshot() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        String ca = submitIntent(a, product, "甲", "13800000001", "学校南门");
        submitIntent(b, product, "乙", "13800000002", "图书馆北门");

        JsonNode before = queryIntent(ca);
        assertEquals("WAITING", before.get("status").asText());
        assertEquals(1, before.get("position").asInt());
        JsonNode historyBefore = customerIntents(a).get("items").get(0);
        String submittedAt = historyBefore.get("submittedAt").asText();

        JsonNode updated = call("PUT", "/api/public/intents/" + ca,
                body().put("name", "甲改").put("phone", "13900000001"), null, 200).body();
        assertEquals("甲改", updated.get("name").asText());
        assertEquals("13900000001", updated.get("phone").asText());
        assertEquals(1, updated.get("position").asInt());

        JsonNode after = customerIntents(a).get("items").get(0);
        assertEquals("甲改", after.get("name").asText());
        assertEquals("13900000001", after.get("phone").asText());
        assertEquals(submittedAt, after.get("submittedAt").asText());
        assertEquals("学校南门", after.get("meetingLocation").asText());
        assertEquals("手工木牌", after.get("productName").asText());
        assertDecimal("20.00", after.get("price"));
    }

    // ---------------------------------------------------------------- RG-02

    @Test
    void rg02_frozenQueueAllowsContactAndCancel() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        Client c = register("regbuyer03", "13800000003", "食堂门口");
        String ca = submitIntent(a, product, "甲", "13800000001", "学校南门");
        String cb = submitIntent(b, product, "乙", "13800000002", "图书馆北门");

        assertEquals("MANUALLY_FROZEN", call("POST", "/api/seller/products/" + product + "/freeze",
                null, seller, 200).body().get("status").asText());
        assertEquals(409, call("POST", "/api/customer/products/" + product + "/intents",
                intentBody("丙", "13800000003", "食堂门口"), c.session(), 409).rawStatus());
        assertEquals(200, call("GET", "/api/public/products/" + product, null, null, 200).rawStatus());
        assertTrue(containsId(publicCatalog("手工木牌"), product));

        assertEquals(200, call("PUT", "/api/public/intents/" + ca,
                body().put("name", "甲改").put("phone", "13900000001"), null, 200).rawStatus());
        assertEquals(204, call("DELETE", "/api/public/intents/" + cb, null, null, 204).rawStatus());
        assertEquals(404, call("GET", "/api/public/intents/" + cb, null, null, 404).rawStatus());

        JsonNode frozenQueue = workbench(product);
        assertEquals(1, frozenQueue.get("waitingCount").asInt());
        assertEquals("甲改", frozenQueue.get("intents").get(0).get("name").asText());

        assertEquals("ON_SALE", call("POST", "/api/seller/products/" + product + "/unfreeze",
                null, seller, 200).body().get("status").asText());
        assertEquals(1, workbench(product).get("waitingCount").asInt());
        assertEquals(1, queryIntent(ca).get("position").asInt());
    }

    // ---------------------------------------------------------------- RG-03

    @Test
    void rg03_inTradeBuyerCannotEditOrCancelButWaitingBuyerCan() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        Client d = register("regbuyer03", "13800000003", "食堂门口");
        String ca = submitIntent(a, product, "甲", "13800000001", "学校南门");
        String cb = submitIntent(b, product, "乙", "13800000002", "图书馆北门");
        submitIntent(d, product, "丁", "13800000003", "食堂门口");

        long active = startTrade(product);
        assertEquals(409, call("PUT", "/api/public/intents/" + ca,
                body().put("name", "甲改").put("phone", "13900000001"), null, 409).rawStatus());
        assertEquals(409, call("DELETE", "/api/public/intents/" + ca, null, null, 409).rawStatus());
        assertEquals(200, call("PUT", "/api/public/intents/" + cb,
                body().put("name", "乙改").put("phone", "13900000002"), null, 200).rawStatus());
        assertEquals(204, call("DELETE", "/api/public/intents/" + cb, null, null, 204).rawStatus());

        finishTrade(active, false, "REQUEUE");
        JsonNode requeued = queryIntent(ca);
        assertEquals("WAITING", requeued.get("status").asText());
        assertEquals(2, requeued.get("position").asInt());
        assertEquals("ON_SALE", productDetail(product).get("status").asText());
        JsonNode queue = workbench(product);
        assertEquals(2, queue.get("waitingCount").asInt());
        assertEquals("丁", queue.get("intents").get(0).get("name").asText());
        assertEquals("甲", queue.get("intents").get(1).get("name").asText());
        assertTrue(queue.get("activeIntent").isNull());
    }

    // ---------------------------------------------------------------- RG-04

    @Test
    void rg04_voidAndRequeueHaveDifferentTokenAndQueueResults() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        String ca = submitIntent(a, product, "甲", "13800000001", "学校南门");
        String cb = submitIntent(b, product, "乙", "13800000002", "图书馆北门");

        long first = startTrade(product);
        finishTrade(first, false, "VOID");
        assertEquals(404, call("GET", "/api/public/intents/" + ca, null, null, 404).rawStatus());
        assertEquals("TRADE_FAILED", customerIntents(a).get("items").get(0).get("status").asText());
        assertEquals(3, productDetail(product).get("stock").asInt());
        assertEquals("ON_SALE", productDetail(product).get("status").asText());

        long second = startTrade(product);
        finishTrade(second, false, "REQUEUE");
        JsonNode requeued = queryIntent(cb);
        assertEquals("WAITING", requeued.get("status").asText());
        assertEquals(1, requeued.get("position").asInt());
        assertEquals(3, productDetail(product).get("stock").asInt());
        assertEquals("ON_SALE", productDetail(product).get("status").asText());
    }

    // ---------------------------------------------------------------- RG-05

    @Test
    void rg05_multiProductQueuesAreIsolatedOnDelist() throws Exception {
        long wood = createProduct("手工木牌", "20.00", 3);
        long bookmark = createProduct("手绘书签", "12.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        String ca = submitIntent(a, wood, "甲", "13800000001", "学校南门");
        String cb = submitIntent(b, bookmark, "乙", "13800000002", "图书馆北门");

        assertEquals(204, call("POST", "/api/seller/products/" + wood + "/delist",
                null, seller, 204).rawStatus());
        assertEquals(404, call("GET", "/api/public/intents/" + ca, null, null, 404).rawStatus());
        assertEquals(1, queryIntent(cb).get("position").asInt());
        assertEquals(404, call("GET", "/api/public/products/" + wood, null, null, 404).rawStatus());

        JsonNode catalog = publicCatalog("手");
        assertFalse(containsId(catalog, wood));
        assertTrue(containsId(catalog, bookmark));
        assertEquals(1, workbench(bookmark).get("waitingCount").asInt());
        assertEquals(3, productDetail(bookmark).get("stock").asInt());
    }

    // ---------------------------------------------------------------- RG-06

    @Test
    void rg06_successWithRemainingStockKeepsProductOnSale() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        String ca = submitIntent(a, product, "甲", "13800000001", "学校南门");
        String cb = submitIntent(b, product, "乙", "13800000002", "图书馆北门");

        finishTrade(startTrade(product), true, null);
        JsonNode detail = productDetail(product);
        assertEquals(2, detail.get("stock").asInt());
        assertEquals("ON_SALE", detail.get("status").asText());
        assertEquals(404, call("GET", "/api/public/intents/" + ca, null, null, 404).rawStatus());
        assertEquals(1, queryIntent(cb).get("position").asInt());
        assertTrue(containsId(publicCatalog("手工木牌"), product));
        assertEquals("TRADE_SUCCESS", customerIntents(a).get("items").get(0).get("status").asText());
    }

    // ---------------------------------------------------------------- RG-07

    @Test
    void rg07_lastItemSuccessDelistsAndFailsOtherWaitingIntents() throws Exception {
        long product = createProduct("手绘书签", "12.00", 1);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        Client c = register("regbuyer03", "13800000003", "食堂门口");
        String ca = submitIntent(a, product, "甲", "13800000001", "学校南门");
        String cb = submitIntent(b, product, "乙", "13800000002", "图书馆北门");

        finishTrade(startTrade(product), true, null);
        assertEquals(404, call("GET", "/api/public/products/" + product, null, null, 404).rawStatus());
        JsonNode sellerItem = sellerProduct(product);
        assertEquals(0, sellerItem.get("stock").asInt());
        assertEquals("DELISTED", sellerItem.get("status").asText());
        assertEquals(404, call("GET", "/api/public/intents/" + ca, null, null, 404).rawStatus());
        assertEquals(404, call("GET", "/api/public/intents/" + cb, null, null, 404).rawStatus());
        assertEquals("TRADE_SUCCESS", customerIntents(a).get("items").get(0).get("status").asText());
        assertEquals("TRADE_FAILED", customerIntents(b).get("items").get(0).get("status").asText());
        assertFalse(containsId(publicCatalog("书签"), product));
        assertEquals(409, call("POST", "/api/customer/products/" + product + "/intents",
                intentBody("丙", "13800000003", "食堂门口"), c.session(), 409).rawStatus());
    }

    // ---------------------------------------------------------------- RG-08

    @Test
    void rg08_legacyGuestIntentIsNotClaimedByCustomerAccount() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        PurchaseIntent legacy = new PurchaseIntent();
        legacy.setProduct(products.findById(product).orElseThrow());
        legacy.setName("甲");
        legacy.setPhone("13800000001");
        legacy.setProductNameSnapshot("手工木牌");
        legacy.setPriceSnapshot(new BigDecimal("20.00"));
        legacy.setPasscode("OLDVISITOR123");
        legacy.setStatus(IntentStatus.WAITING);
        intents.saveAndFlush(legacy);

        JsonNode queried = queryIntent("OLDVISITOR123");
        assertEquals("WAITING", queried.get("status").asText());
        assertEquals(1, queried.get("position").asInt());

        Client a = register("regbuyer01", "13800000001", "学校南门");
        assertEquals(0, customerIntents(a).get("total").asInt());
        JsonNode row = workbench(product).get("intents").get(0);
        assertTrue(row.get("customerUsername").isNull());
        assertTrue(row.get("meetingLocation").isNull());
        assertEquals(1, queryIntent("OLDVISITOR123").get("position").asInt());
    }

    // ---------------------------------------------------------------- RG-09

    @Test
    void rg09_customerIntentOwnershipAndSellerQuery() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        submitIntent(a, product, "甲", "13800000001", "东门快递柜");

        JsonNode session = call("GET", "/api/customer/session", null, a.session(), 200).body();
        assertEquals("学校南门", session.get("customer").get("defaultLocation").asText());
        JsonNode own = customerIntents(a).get("items").get(0);
        assertEquals("东门快递柜", own.get("meetingLocation").asText());

        JsonNode search = call("GET", "/api/seller/customers?q=regbuyer01&page=0&size=20",
                null, seller, 200).body();
        assertEquals(1, search.get("total").asInt());
        long customerId = search.get("items").get(0).get("id").asLong();
        ApiResponse history = call("GET", "/api/seller/customers/" + customerId + "/orders?page=0&size=20",
                null, seller, 200);
        JsonNode item = history.body().get("items").get(0);
        assertEquals("手工木牌", item.get("productName").asText());
        assertEquals("东门快递柜", item.get("meetingLocation").asText());
        assertEquals("甲", item.get("name").asText());
        assertTrue(item.get("passcode").isNull());
        assertFalse(history.rawBody().contains("passwordHash"));
    }

    // ---------------------------------------------------------------- RG-10

    @Test
    void rg10_intentSnapshotSurvivesProductRenameAndRepricing() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        submitIntent(a, product, "甲", "13800000001", "学校南门");

        assertEquals(200, call("PUT", "/api/seller/products/" + product,
                body().put("name", "木牌 Pro").put("price", new BigDecimal("25.00")), seller, 200).rawStatus());
        JsonNode old = customerIntents(a).get("items").get(0);
        assertEquals("手工木牌", old.get("productName").asText());
        assertDecimal("20.00", old.get("price"));

        JsonNode detail = productDetail(product);
        assertEquals("木牌 Pro", detail.get("name").asText());
        assertDecimal("25.00", detail.get("price"));

        submitIntent(b, product, "乙", "13800000002", "图书馆北门");
        JsonNode fresh = customerIntents(b).get("items").get(0);
        assertEquals("木牌 Pro", fresh.get("productName").asText());
        assertDecimal("25.00", fresh.get("price"));
    }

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

    @Test
    void rg12_frozenAndInTradeProductsRemainVisibleButRejectNewIntents() throws Exception {
        long parent = createCategory("手作", null);
        long child = createCategory("木作", parent);
        long product = createProduct("手工木牌", "20.00", 3, null, List.of(), child);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        String ca = submitIntent(a, product, "甲", "13800000001", "学校南门");

        assertEquals(200, call("POST", "/api/seller/products/" + product + "/freeze",
                null, seller, 200).rawStatus());
        assertEquals("MANUALLY_FROZEN", productDetail(product).get("status").asText());
        assertTrue(containsId(publicCatalog("手工木牌"), product));
        JsonNode byCategory = call("GET", "/api/public/products?categoryId=" + parent + "&page=0&size=50",
                null, null, 200).body();
        assertTrue(containsId(byCategory, product));
        assertEquals(409, call("POST", "/api/customer/products/" + product + "/intents",
                intentBody("乙", "13800000002", "图书馆北门"), b.session(), 409).rawStatus());
        assertEquals(200, call("PUT", "/api/public/intents/" + ca,
                body().put("name", "甲改").put("phone", "13900000001"), null, 200).rawStatus());

        assertEquals(200, call("POST", "/api/seller/products/" + product + "/unfreeze",
                null, seller, 200).rawStatus());
        long active = startTrade(product);
        assertEquals("IN_TRADE", productDetail(product).get("status").asText());
        assertTrue(containsId(publicCatalog("手工木牌"), product));
        assertEquals(409, call("POST", "/api/customer/products/" + product + "/intents",
                intentBody("乙", "13800000002", "图书馆北门"), b.session(), 409).rawStatus());
        finishTrade(active, true, null);
        assertEquals("ON_SALE", productDetail(product).get("status").asText());
    }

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

    @Test
    void rg15_stockDeductsAtPaymentAndCancellationRestoresOnce() throws Exception {
        long product = createProduct("手绘书签", "12.00", 1);
        Client buyer = register("regbuyer01", "13800000001", "学校南门");
        Client waiting = register("regbuyer02", "13800000002", "图书馆北门");
        long address = addAddress(buyer);
        setCart(buyer, product, 1);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-15", address, "WECHAT", product), buyer.session(), 201).body();
        long orderId = order.get("id").asLong();
        assertEquals("PENDING_PAYMENT", order.get("status").asText());
        assertEquals(1, productDetail(product).get("stock").asInt());
        String passcode = submitIntent(waiting, product, "乙", "13800000002", "图书馆北门");

        JsonNode paid = pay(buyer, orderId, "SUCCESS");
        assertEquals("PAID", paid.get("status").asText());
        JsonNode sold = sellerProduct(product);
        assertEquals(0, sold.get("stock").asInt());
        assertEquals("DELISTED", sold.get("status").asText());
        assertEquals(404, call("GET", "/api/public/intents/" + passcode, null, null, 404).rawStatus());
        assertEquals("TRADE_FAILED", customerIntents(waiting).get("items").get(0).get("status").asText());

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

    @Test
    void rg20_intentSnapshotAndCartCurrentPriceCoexist() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        long address = addAddress(a);
        submitIntent(a, product, "甲", "13800000001", "学校南门");
        setCart(a, product, 1);
        call("PUT", "/api/seller/products/" + product,
                body().put("name", "手工木牌").put("price", new BigDecimal("25.00")), seller, 200);

        assertDecimal("20.00", customerIntents(a).get("items").get(0).get("price"));
        JsonNode cart = call("GET", "/api/customer/cart", null, a.session(), 200).body();
        assertDecimal("25.00", cart.get(0).get("price"));
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-20", address, "CREDIT_CARD", product), a.session(), 201).body();
        assertDecimal("25.00", order.get("total"));
        assertDecimal("25.00", order.get("items").get(0).get("unitPrice"));
    }

    // ---------------------------------------------------------------- RG-21

    @Test
    void rg21_orderPurchasingLastItemEndsWaitingIntentQueue() throws Exception {
        long product = createProduct("手绘书签", "12.00", 1);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        long address = addAddress(b);
        String passcode = submitIntent(a, product, "甲", "13800000001", "学校南门");
        setCart(b, product, 1);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-21", address, "ALIPAY", product), b.session(), 201).body();
        pay(b, order.get("id").asLong(), "SUCCESS");

        assertEquals("DELISTED", sellerProduct(product).get("status").asText());
        assertEquals(0, sellerProduct(product).get("stock").asInt());
        assertEquals(404, call("GET", "/api/public/intents/" + passcode, null, null, 404).rawStatus());
        assertEquals("TRADE_FAILED", customerIntents(a).get("items").get(0).get("status").asText());
        assertEquals("PAID", call("GET", "/api/customer/shop-orders/" + order.get("id").asLong(),
                null, b.session(), 200).body().get("status").asText());
    }

    // ---------------------------------------------------------------- RG-22

    @Test
    void rg22_intentSuccessReducesStockAndCartCheckoutRevalidates() throws Exception {
        long product = createProduct("手工木牌", "20.00", 2);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        long address = addAddress(b);
        submitIntent(a, product, "甲", "13800000001", "学校南门");
        setCart(b, product, 2);

        finishTrade(startTrade(product), true, null);
        assertEquals(1, productDetail(product).get("stock").asInt());
        assertEquals("ON_SALE", productDetail(product).get("status").asText());
        assertEquals(409, call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-22", address, "WECHAT", product), b.session(), 409).rawStatus());
        JsonNode cart = call("GET", "/api/customer/cart", null, b.session(), 200).body();
        assertEquals(2, cart.get(0).get("quantity").asInt());
        assertEquals(0, call("GET", "/api/customer/shop-orders?page=0&size=20",
                null, b.session(), 200).body().get("total").asInt());
    }

    // ---------------------------------------------------------------- RG-23

    @Test
    void rg23_orderCancelRestoresStockButDoesNotReviveFailedIntent() throws Exception {
        long product = createProduct("手绘书签", "12.00", 1);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        long address = addAddress(b);
        String passcode = submitIntent(a, product, "甲", "13800000001", "学校南门");
        setCart(b, product, 1);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-23", address, "ALIPAY", product), b.session(), 201).body();
        long orderId = order.get("id").asLong();
        pay(b, orderId, "SUCCESS");
        assertEquals("TRADE_FAILED", customerIntents(a).get("items").get(0).get("status").asText());

        JsonNode cancelled = call("POST", "/api/customer/shop-orders/" + orderId + "/cancel",
                null, b.session(), 200).body();
        assertEquals("CANCELLED", cancelled.get("status").asText());
        assertEquals(1, productDetail(product).get("stock").asInt());
        assertEquals("ON_SALE", productDetail(product).get("status").asText());
        assertEquals(404, call("GET", "/api/public/intents/" + passcode, null, null, 404).rawStatus());
        assertEquals("TRADE_FAILED", customerIntents(a).get("items").get(0).get("status").asText());

        String fresh = submitIntent(a, product, "甲", "13800000001", "学校南门");
        assertEquals(1, queryIntent(fresh).get("position").asInt());
    }

    // ---------------------------------------------------------------- RG-24

    @Test
    void rg24_frozenProductBlocksNewCartAddsAndCheckoutUntilUnfrozen() throws Exception {
        long product = createProduct("手工木牌", "20.00", 3);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        long address = addAddress(a);
        setCart(a, product, 1);
        call("POST", "/api/seller/products/" + product + "/freeze", null, seller, 200);

        JsonNode cart = call("GET", "/api/customer/cart", null, a.session(), 200).body();
        assertEquals(1, cart.size());
        assertEquals("MANUALLY_FROZEN", cart.get(0).get("status").asText());
        assertEquals(409, call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-24", address, "ALIPAY", product), a.session(), 409).rawStatus());
        call("DELETE", "/api/customer/cart/" + product, null, a.session(), 204);
        assertEquals(409, call("PUT", "/api/customer/cart/" + product,
                body().put("quantity", 1), a.session(), 409).rawStatus());

        call("POST", "/api/seller/products/" + product + "/unfreeze", null, seller, 200);
        assertEquals(200, call("PUT", "/api/customer/cart/" + product,
                body().put("quantity", 1), a.session(), 200).rawStatus());
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-24b", address, "ALIPAY", product), a.session(), 201).body();
        assertEquals("PENDING_PAYMENT", order.get("status").asText());
        assertEquals(3, productDetail(product).get("stock").asInt());
    }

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

    @Test
    void rg26_fourRoundEndToEndFlow() throws Exception {
        long wood = createProduct("手工木牌", "20.00", 3);
        long bookmark = createProduct("手绘书签", "12.00", 2);
        long cup = createProduct("陶瓷杯", "30.00", 5);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        String ca = submitIntent(a, wood, "甲", "13800000001", "学校南门");
        submitIntent(b, wood, "乙", "13800000002", "图书馆北门");

        call("POST", "/api/seller/products/" + wood + "/freeze", null, seller, 200);
        call("POST", "/api/seller/products/" + wood + "/unfreeze", null, seller, 200);
        call("PUT", "/api/public/intents/" + ca,
                body().put("name", "甲改").put("phone", "13900000001"), null, 200);
        finishTrade(startTrade(wood), true, null);
        assertEquals(2, productDetail(wood).get("stock").asInt());
        assertEquals(404, call("GET", "/api/public/intents/" + ca, null, null, 404).rawStatus());
        assertEquals("TRADE_SUCCESS", customerIntents(a).get("items").get(0).get("status").asText());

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

        assertEquals(1, productDetail(wood).get("stock").asInt());
        assertEquals(1, productDetail(bookmark).get("stock").asInt());
        assertEquals(1, queryIntentByHistory(b).get("position").asInt());
        assertEquals("WAITING", queryIntentByHistory(b).get("status").asText());
    }

    // ---------------------------------------------------------------- RG-27

    @Test
    void rg27_twoCustomersCannotSeeEachOthersData() throws Exception {
        long wood = createProduct("手工木牌", "20.00", 3);
        long bookmark = createProduct("手绘书签", "12.00", 2);
        long cup = createProduct("陶瓷杯", "30.00", 5);
        Client a = register("regbuyer01", "13800000001", "学校南门");
        Client b = register("regbuyer02", "13800000002", "图书馆北门");
        long address = addAddress(a);
        submitIntent(a, wood, "甲", "13800000001", "学校南门");
        setCart(a, bookmark, 1);
        setFavorite(a, cup);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-27", address, "ALIPAY", bookmark), a.session(), 201).body();
        long orderId = order.get("id").asLong();

        assertEquals(1, call("GET", "/api/customer/orders?page=0&size=20",
                null, a.session(), 200).body().get("total").asInt());
        assertEquals(1, call("GET", "/api/customer/shop-orders?page=0&size=20",
                null, a.session(), 200).body().get("total").asInt());
        assertEquals(0, call("GET", "/api/customer/cart", null, a.session(), 200).body().size());
        assertEquals(1, call("GET", "/api/customer/favorites", null, a.session(), 200).body().size());

        assertEquals(0, call("GET", "/api/customer/orders?page=0&size=20",
                null, b.session(), 200).body().get("total").asInt());
        assertEquals(0, call("GET", "/api/customer/shop-orders?page=0&size=20",
                null, b.session(), 200).body().get("total").asInt());
        assertEquals(0, call("GET", "/api/customer/cart", null, b.session(), 200).body().size());
        assertEquals(0, call("GET", "/api/customer/favorites", null, b.session(), 200).body().size());
        assertEquals(404, call("GET", "/api/customer/shop-orders/" + orderId,
                null, b.session(), 404).rawStatus());

        JsonNode search = call("GET", "/api/seller/customers?q=regbuyer01&page=0&size=20",
                null, seller, 200).body();
        long customerId = search.get("items").get(0).get("id").asLong();
        ApiResponse history = call("GET", "/api/seller/customers/" + customerId + "/orders?page=0&size=20",
                null, seller, 200);
        assertEquals(1, history.body().get("total").asInt());
        assertTrue(history.body().get("items").get(0).get("passcode").isNull());
        assertFalse(history.rawBody().contains("passwordHash"));
    }

    // ---------------------------------------------------------------- RG-28

    @Test
    void rg28_legacyDataWorksAlongsideNewFeatures() throws Exception {
        long legacyProduct = createProduct("旧木牌", "18.00", 2, null, List.of("/uploads/legacy.png"), null);
        PurchaseIntent legacy = new PurchaseIntent();
        legacy.setProduct(products.findById(legacyProduct).orElseThrow());
        legacy.setName("旧访客");
        legacy.setPhone("13800000009");
        legacy.setProductNameSnapshot("旧木牌");
        legacy.setPriceSnapshot(new BigDecimal("18.00"));
        legacy.setPasscode("OLDVISITOR123");
        legacy.setStatus(IntentStatus.WAITING);
        intents.saveAndFlush(legacy);

        assertEquals(1, productDetail(legacyProduct).get("images").size());
        assertEquals(1, queryIntent("OLDVISITOR123").get("position").asInt());
        JsonNode queue = workbench(legacyProduct);
        assertTrue(queue.get("intents").get(0).get("customerUsername").isNull());
        assertTrue(queue.get("intents").get(0).get("meetingLocation").isNull());

        long newProduct = createProduct("新木牌", "22.00", 2, null,
                List.of("/uploads/new1.png", "/uploads/new2.png"), null);
        Client a = register("newbuyer", "13800000001", "学校南门");
        long address = addAddress(a);
        setCart(a, newProduct, 1);
        JsonNode order = call("POST", "/api/customer/checkout",
                checkoutBody("reg-K-28", address, "ALIPAY", newProduct), a.session(), 201).body();
        pay(a, order.get("id").asLong(), "SUCCESS");
        assertEquals(1, productDetail(newProduct).get("stock").asInt());
        assertEquals(2, productDetail(newProduct).get("images").size());
        assertEquals("WAITING", queryIntent("OLDVISITOR123").get("status").asText());
        assertEquals(0, customerIntents(a).get("total").asInt());
    }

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
                .put("phone", phone).put("defaultLocation", location);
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

    private String submitIntent(Client client, long product, String name, String phone, String location) throws Exception {
        return call("POST", "/api/customer/products/" + product + "/intents",
                intentBody(name, phone, location), client.session(), 201).body().get("passcode").asText();
    }

    private ObjectNode intentBody(String name, String phone, String location) {
        return body().put("name", name).put("phone", phone).put("meetingLocation", location);
    }

    private JsonNode queryIntent(String passcode) throws Exception {
        return call("GET", "/api/public/intents/" + passcode, null, null, 200).body();
    }

    private JsonNode workbench(long product) throws Exception {
        return call("GET", "/api/seller/products/" + product + "/workbench", null, seller, 200).body();
    }

    private long startTrade(long product) throws Exception {
        return call("POST", "/api/seller/products/" + product + "/trades/start",
                null, seller, 200).body().get("id").asLong();
    }

    private void finishTrade(long intentId, boolean success, String disposition) throws Exception {
        ObjectNode payload = body().put("success", success);
        if (disposition != null) payload.put("disposition", disposition);
        call("POST", "/api/seller/trades/" + intentId + "/result", payload, seller, 204);
    }

    private JsonNode customerIntents(Client client) throws Exception {
        return call("GET", "/api/customer/orders?page=0&size=50", null, client.session(), 200).body();
    }

    private JsonNode queryIntentByHistory(Client client) throws Exception {
        return customerIntents(client).get("items").get(0);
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
