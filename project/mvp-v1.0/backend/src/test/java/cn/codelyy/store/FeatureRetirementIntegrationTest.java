package cn.codelyy.store;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.http.MediaType;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class FeatureRetirementIntegrationTest extends FixtureTestSupport {
    @Test void everyRetiredEndpointReturns404WithAndWithoutSellerSession() throws Exception {
        var seller=(MockHttpSession)mvc.perform(post("/api/seller/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"admin\",\"password\":\"123456\"}")).andExpect(status().isOk()).andReturn().getRequest().getSession(false);
        String[][] routes={
            {"POST","/api/public/intents"},{"GET","/api/public/intents/OLD123"},{"PUT","/api/public/intents/OLD123"},{"DELETE","/api/public/intents/OLD123"},
            {"POST","/api/public/products/1/intents"},{"POST","/api/customer/products/1/intents"},{"GET","/api/customer/orders"},{"GET","/api/seller/customers/1/orders"},
            {"GET","/api/seller/workbench"},{"GET","/api/seller/products/1/workbench"},
            {"POST","/api/seller/products/1/freeze"},{"POST","/api/seller/products/1/unfreeze"},
            {"POST","/api/seller/products/current/freeze"},{"POST","/api/seller/products/current/unfreeze"},
            {"POST","/api/seller/products/1/trades/start"},{"POST","/api/seller/trades/start"},
            {"POST","/api/seller/trades/1/result"},{"POST","/api/seller/intents/1/action"}
        };
        for(var route:routes)for(boolean authenticated:new boolean[]{false,true}) {
            var request=MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(route[0]),route[1]);
            if(authenticated)request.session(seller);
            mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isNotFound());
        }
        assertEquals(0,products.count());assertEquals(0,customers.count());
    }
    @Test void sellerProductEndpointsStillRequireAuthentication() throws Exception {
        mvc.perform(get("/api/seller/products")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/seller/products").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
    }
    @Test void registerNeedsNoRetiredLocationAndResponseDoesNotLeakIt() throws Exception {
        var response=mvc.perform(post("/api/customer/register").contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"newbuyer\",\"password\":\"Buyer1234\",\"phone\":\"13800000001\"}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.customer.defaultLocation").doesNotExist()).andReturn();
        assertFalse(response.getResponse().getContentAsString().contains("passwordHash"));
        assertEquals(1,customers.count());
    }
}
