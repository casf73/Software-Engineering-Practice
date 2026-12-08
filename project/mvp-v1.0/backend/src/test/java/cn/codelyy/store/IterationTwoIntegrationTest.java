package cn.codelyy.store;

import cn.codelyy.store.domain.SellerAccount;
import cn.codelyy.store.repository.ProductRepository;
import cn.codelyy.store.repository.SellerAccountRepository;
import cn.codelyy.store.service.PasswordHasher;
import cn.codelyy.store.service.SellerCredentialService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:iteration-two;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.upload-directory=target/iteration-two-uploads"
})
@AutoConfigureMockMvc
class IterationTwoIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ProductRepository products;
    @Autowired SellerAccountRepository accounts;
    @Autowired SellerCredentialService credentials;

    @BeforeEach
    void reset() {
        products.deleteAll();
        SellerAccount account = accounts.findById(1L).orElseThrow();
        account.setPasswordHash(PasswordHasher.hash("123456"));
        account.setSessionVersion(account.getSessionVersion() + 1);
        accounts.saveAndFlush(account);
    }

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #4）")
    @Test
    void contactUpdateKeepsCodeAndQueueTimes() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #4、#11-#12）")
    @Test
    void waitingBuyerCanEditDuringBothKindsOfFreezeButActiveBuyerCannot() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #3-#5）")
    @Test
    void invalidOrCancelledCodesAndInvalidContactAreRejected() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #12、#17）")
    @Test
    void manualFreezePreservesQueueAndEnforcesAllBoundaries() {}

    @Disabled("随 V6.0 功能退役停用（对应删除清单 #11-#12）")
    @Test
    void tradeFreezeCannotBeManuallyUnlocked() {}

    @Test
    void sellerEndpointsRequireLogin() throws Exception {
        mvc.perform(put("/api/seller/password").contentType(MediaType.APPLICATION_JSON)
                .content(password("123456", "new-password"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/seller/products")).andExpect(status().isUnauthorized());
    }

    @Test
    void passwordChangeChecksCurrentPasswordAndMinimumLength() throws Exception {
        MockHttpSession seller = login("123456");
        mvc.perform(put("/api/seller/password").session(seller).contentType(MediaType.APPLICATION_JSON)
                .content(password("wrong", "new-password"))).andExpect(status().isBadRequest());
        mvc.perform(put("/api/seller/password").session(seller).contentType(MediaType.APPLICATION_JSON)
                .content(password("123456", "short"))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/seller/products").session(seller)).andExpect(status().isOk());
        login("123456");
    }

    @Test
    void passwordChangeRevokesAllSessionsAndDoesNotResetAtStartup() throws Exception {
        MockHttpSession first = login("123456");
        MockHttpSession second = login("123456");
        mvc.perform(put("/api/seller/password").session(first).contentType(MediaType.APPLICATION_JSON)
                .content(password("123456", "new-password-2026"))).andExpect(status().isNoContent());
        assertFalse(first.isInvalid(), "改密只移除卖家身份，不能销毁独立客户会话");
        assertNull(first.getAttribute(cn.codelyy.store.config.SellerAuthInterceptor.SESSION_KEY));
        mvc.perform(get("/api/seller/products").session(first)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/seller/products").session(second)).andExpect(status().isUnauthorized());
        JsonNode session = body(mvc.perform(get("/api/seller/session").session(second)).andReturn());
        assertFalse(session.path("authenticated").asBoolean());
        mvc.perform(post("/api/seller/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"123456\"}")).andExpect(status().isUnauthorized());
        String stored = accounts.findById(1L).orElseThrow().getPasswordHash();
        assertNotEquals("new-password-2026", stored);
        assertTrue(PasswordHasher.matches("new-password-2026", stored));
        credentials.run(new DefaultApplicationArguments(new String[0]));
        assertEquals(stored, accounts.findById(1L).orElseThrow().getPasswordHash());
        MockHttpSession updated = login("new-password-2026");
        mvc.perform(get("/api/seller/products").session(updated)).andExpect(status().isOk());
    }

    @Test
    void equalPasswordsUseDifferentRandomSalts() {
        String first = PasswordHasher.hash("same-password");
        String second = PasswordHasher.hash("same-password");
        assertNotEquals(first, second);
        assertTrue(PasswordHasher.matches("same-password", first));
        assertTrue(PasswordHasher.matches("same-password", second));
        assertFalse(PasswordHasher.matches("wrong-password", first));
        assertFalse(PasswordHasher.matches("same-password", "malformed"));
    }

    private MockHttpSession login(String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/seller/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("username", "admin", "password", password))))
                .andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
    private String password(String old, String next) throws Exception {
        return mapper.writeValueAsString(Map.of("currentPassword", old, "newPassword", next));
    }
    private JsonNode body(MvcResult result) throws Exception {
        return mapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
