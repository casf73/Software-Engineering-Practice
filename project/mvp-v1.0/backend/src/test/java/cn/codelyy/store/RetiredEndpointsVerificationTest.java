package cn.codelyy.store;

import cn.codelyy.store.domain.Customer;
import cn.codelyy.store.domain.Product;
import cn.codelyy.store.domain.ProductStatus;
import cn.codelyy.store.repository.CustomerRepository;
import cn.codelyy.store.repository.ProductRepository;
import cn.codelyy.store.service.CustomerService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:retired-endpoints;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.upload-directory=target/retired-endpoints-uploads"
})
@AutoConfigureMockMvc
@Transactional
@DisplayName("V6.0 已退役端点 404 验证与核心注册浏览验证")
class RetiredEndpointsVerificationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ProductRepository products;
    @Autowired CustomerRepository customers;

    Product product;
    Customer customer;

    @BeforeEach
    void setup() {
        product = new Product();
        product.setName("在售验证商品");
        product.setPrice(new BigDecimal("88.50"));
        product.setStock(2);
        product.setStatus(ProductStatus.ON_SALE);
        products.saveAndFlush(product);

        customer = new Customer();
        customer.setUsername("buyer_v6");
        customer.setUsernameKey("buyer_v6");
        customer.setPasswordHash("unused-test-hash");
        customer.setPhone("13800000001");
        customers.saveAndFlush(customer);
    }

    private MockHttpSession customerSession() {
        var session = new MockHttpSession();
        session.setAttribute(CustomerService.SESSION_KEY, customer.getId());
        return session;
    }

    private MockHttpSession sellerSession() throws Exception {
        var result = mvc.perform(post("/api/seller/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    @DisplayName("所有已下线的公开与客户意向/口令码端点均返回 404")
    void retiredPublicAndCustomerIntentEndpointsReturn404() throws Exception {
        String body = mapper.writeValueAsString(Map.of("name", "买家", "phone", "13800000001"));
        MockHttpSession session = customerSession();

        mvc.perform(post("/api/public/intents").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/public/products/" + product.getId() + "/intents")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/public/intents/TESTCODE01")).andExpect(status().isNotFound());
        mvc.perform(put("/api/public/intents/TESTCODE01").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/public/intents/TESTCODE01")).andExpect(status().isNotFound());

        mvc.perform(post("/api/customer/products/" + product.getId() + "/intents")
                        .session(session).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/customer/orders").session(session)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("所有已下线的卖家交易/冻结/工作台端点均返回 404")
    void retiredSellerEndpointsReturn404() throws Exception {
        MockHttpSession seller = sellerSession();
        Long id = product.getId();

        mvc.perform(get("/api/seller/workbench").session(seller)).andExpect(status().isNotFound());
        mvc.perform(get("/api/seller/products/" + id + "/workbench").session(seller)).andExpect(status().isNotFound());
        mvc.perform(post("/api/seller/products/" + id + "/freeze").session(seller)).andExpect(status().isNotFound());
        mvc.perform(post("/api/seller/products/" + id + "/unfreeze").session(seller)).andExpect(status().isNotFound());
        mvc.perform(post("/api/seller/products/current/freeze").session(seller)).andExpect(status().isNotFound());
        mvc.perform(post("/api/seller/products/current/unfreeze").session(seller)).andExpect(status().isNotFound());
        mvc.perform(post("/api/seller/trades/start").session(seller)).andExpect(status().isNotFound());
        mvc.perform(post("/api/seller/products/" + id + "/trades/start").session(seller)).andExpect(status().isNotFound());
        mvc.perform(post("/api/seller/trades/1/result").session(seller)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"success\":true}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/seller/intents/1/action").session(seller)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"VOID\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/seller/customers/" + customer.getId() + "/orders").session(seller))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("商品浏览与无 defaultLocation 的客户注册保持正常")
    void browsingAndCustomerRegistrationWithoutDefaultLocationWork() throws Exception {
        mvc.perform(get("/api/public/products")).andExpect(status().isOk());
        mvc.perform(get("/api/public/products/" + product.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ON_SALE"));

        mvc.perform(post("/api/customer/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "username", "new_buyer_v6",
                                "password", "Password1234",
                                "phone", "13900001234"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.customer.username").value("new_buyer_v6"))
                .andExpect(jsonPath("$.customer.defaultLocation").doesNotExist());
    }
}
