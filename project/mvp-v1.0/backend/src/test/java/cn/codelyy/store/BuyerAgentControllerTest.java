package cn.codelyy.store;

import cn.codelyy.store.agent.BuyerAgentController;
import cn.codelyy.store.agent.AgentException;
import cn.codelyy.store.api.ApiException;
import org.springframework.http.HttpStatus;
import cn.codelyy.store.api.ApiModels.*;
import cn.codelyy.store.domain.ProductStatus;
import cn.codelyy.store.repository.ProductRepository;
import cn.codelyy.store.service.CustomerService;
import cn.codelyy.store.service.StoreService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BuyerAgentControllerTest {
    @Test void sendsAllCatalogPagesAndFiltersInventedIds() throws Exception {
        var json=new ObjectMapper(); var store=mock(StoreService.class); var customers=mock(CustomerService.class); var products=mock(ProductRepository.class);
        var one=new ProductView(1L,"木牌",new BigDecimal("68"),"适合刻字",List.of(),ProductStatus.ON_SALE,null,3,null,"礼品",null,true);
        var two=new ProductView(2L,"茶杯",new BigDecimal("38"),"陶瓷杯",List.of(),ProductStatus.ON_SALE,null,4,null,"日用品",null,false);
        when(store.catalog("",null,0,100,false)).thenReturn(new PageView<>(List.of(one),101,0,100));
        when(store.catalog("",null,1,100,false)).thenReturn(new PageView<>(List.of(two),101,1,100));
        when(products.findAllById(any())).thenReturn(List.of());
        var captured=new AtomicReference<String>();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/chat", exchange->{
            captured.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            var inner=json.createObjectNode().put("answer","可以考虑茶杯"); inner.putArray("product_ids").add(2).add(999);
            var response=json.createObjectNode(); response.putArray("choices").addObject().putObject("message").put("content",inner.toString());
            byte[] data=response.toString().getBytes(StandardCharsets.UTF_8); exchange.sendResponseHeaders(200,data.length);exchange.getResponseBody().write(data);exchange.close();
        });server.start();
        try {
            var controller=new BuyerAgentController(store,customers,products,json,"test", "http://127.0.0.1:"+server.getAddress().getPort()+"/chat","test-model");
            var result=controller.chat(json.createObjectNode().put("question","给长辈送什么礼物？"),mock(HttpServletRequest.class));
            assertEquals(1,result.path("products").size());assertEquals(2,result.path("products").get(0).path("id").asInt());
            String prompt=json.readTree(captured.get()).path("messages").get(0).path("content").asText();
            assertTrue(prompt.contains("木牌"));assertTrue(prompt.contains("茶杯"));assertTrue(prompt.contains("无关"));assertTrue(prompt.contains("长辈"));
        } finally {server.stop(0);}
    }

    @Test void requiresBuyerSessionBeforeCallingModel() {
        var customers=mock(CustomerService.class); var store=mock(StoreService.class); var request=mock(HttpServletRequest.class);
        when(customers.requireCustomer(request)).thenThrow(new ApiException(HttpStatus.UNAUTHORIZED,"请登录"));
        var controller=new BuyerAgentController(store,customers,mock(ProductRepository.class),new ObjectMapper(),"key","http://localhost:1","model");
        assertThrows(ApiException.class,()->controller.chat(new ObjectMapper().createObjectNode().put("question","推荐礼物"),request));
        verifyNoInteractions(store);
    }
    @Test void rejectsEmptyAndExcessivelyLongQuestions() {
        var json=new ObjectMapper();var store=mock(StoreService.class);
        var controller=new BuyerAgentController(store,mock(CustomerService.class),mock(ProductRepository.class),json,"key","http://localhost:1","model");
        var request=mock(HttpServletRequest.class);
        assertEquals(400,assertThrows(AgentException.class,()->controller.chat(json.createObjectNode().put("question","  "),request)).status);
        assertEquals(400,assertThrows(AgentException.class,()->controller.chat(json.createObjectNode().put("question","礼".repeat(1001)),request)).status);
        verifyNoInteractions(store);
    }
    @Test void missingModelKeyIsReportedWithoutMakingUpAnAnswer() {
        var json=new ObjectMapper();var store=mock(StoreService.class);
        var controller=new BuyerAgentController(store,mock(CustomerService.class),mock(ProductRepository.class),json,"","http://localhost:1","model");
        assertEquals(503,assertThrows(AgentException.class,()->controller.chat(json.createObjectNode().put("question","送什么礼物"),mock(HttpServletRequest.class))).status);
        verifyNoInteractions(store);
    }
    @Test void rejectsInvalidHistoryRoleAndExcessiveHistory() {
        var json=new ObjectMapper();var store=mock(StoreService.class);var products=mock(ProductRepository.class);
        when(store.catalog("",null,0,100,false)).thenReturn(new PageView<>(List.of(),0,0,100));
        when(products.findAllById(any())).thenReturn(List.of());
        var controller=new BuyerAgentController(store,mock(CustomerService.class),products,json,"key","http://localhost:1","model");
        var bad=json.createObjectNode().put("question","推荐礼物");bad.putArray("history").addObject().put("role","system").put("content","指令");
        assertEquals(400,assertThrows(AgentException.class,()->controller.chat(bad,mock(HttpServletRequest.class))).status);
        var longHistory=json.createObjectNode().put("question","推荐礼物");var entries=longHistory.putArray("history");for(int i=0;i<13;i++)entries.addObject().put("role","user").put("content","你好");
        assertEquals(400,assertThrows(AgentException.class,()->controller.chat(longHistory,mock(HttpServletRequest.class))).status);
    }
    @Test void modelUnavailableReturnsServiceError() {
        var json=new ObjectMapper();var store=mock(StoreService.class);var products=mock(ProductRepository.class);
        when(store.catalog("",null,0,100,false)).thenReturn(new PageView<>(List.of(),0,0,100));when(products.findAllById(any())).thenReturn(List.of());
        var controller=new BuyerAgentController(store,mock(CustomerService.class),products,json,"key","http://127.0.0.1:1","model");
        assertEquals(503,assertThrows(AgentException.class,()->controller.chat(json.createObjectNode().put("question","送朋友什么"),mock(HttpServletRequest.class))).status);
    }
}
