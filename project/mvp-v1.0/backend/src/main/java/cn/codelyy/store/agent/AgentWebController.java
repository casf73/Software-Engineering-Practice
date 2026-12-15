package cn.codelyy.store.agent;

import cn.codelyy.store.api.*;
import cn.codelyy.store.domain.Customer;
import cn.codelyy.store.commerce.CommerceService;
import cn.codelyy.store.service.*;
import cn.codelyy.store.repository.SellerAccountRepository;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import jakarta.persistence.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@RestController
public class AgentWebController {
    private final AgentService service;
    private final MerchantChat chat;
    private final AgentSelfTest selfTest;
    private final CommerceService commerce;
    private final CustomerService customers;
    private final SellerAccountRepository sellers;
    private final EntityManager db;
    private final ObjectMapper json;
    public AgentWebController(AgentService service,MerchantChat chat,CommerceService commerce,CustomerService customers,
            SellerAccountRepository sellers,EntityManager db,ObjectMapper json,AgentSelfTest selfTest){
        this.service=service;this.chat=chat;this.commerce=commerce;this.customers=customers;this.sellers=sellers;this.db=db;this.json=json;this.selfTest=selfTest;
    }
    @GetMapping("/api/seller/agent/settings") public ObjectNode settings(){return service.settings();}
    @PutMapping("/api/seller/agent/settings") public ObjectNode settings(@RequestBody ObjectNode body){return service.saveSettings(body);}
    @PostMapping("/api/seller/agent/key") public ObjectNode rotate(){return service.rotateKey();}
    @PostMapping("/api/seller/agent/request") public ObjectNode invoke(@RequestBody ObjectNode body) throws Exception {return selfTest.invoke(body);}
    @PostMapping("/api/seller/agent/test") public ObjectNode test(){return selfTest.run();}
    @PostMapping("/api/seller/agent/submit") public ObjectNode submit(){return service.submit();}
    @GetMapping("/api/seller/agent/calls") public Object calls(){return service.calls();}
    @GetMapping("/api/seller/products/{id}/agent-information") public ObjectNode info(@PathVariable Long id){return service.information(id);}
    @PutMapping("/api/seller/products/{id}/agent-information") public ObjectNode info(@PathVariable Long id,@RequestBody ObjectNode body){return service.saveInformation(id,body);}
    @GetMapping("/api/seller/products/{id}/agent-preview") public ObjectNode preview(@PathVariable Long id){return service.preview(id);}
    @PostMapping("/api/seller/agent/chat") public ObjectNode chat(@RequestBody ObjectNode body){return chat.ask(body);}
    public record Claim(@NotNull @Positive Long orderId,@NotBlank @Email String email,String password){}
    @Transactional
    @PostMapping("/api/customer/claim")
    public ObjectNode claim(@Valid @RequestBody Claim body,HttpServletRequest request){
        sellers.findLockedById(1L).orElseThrow();
        Customer owner=commerce.agentOrderOwner(body.orderId());
        if(owner.getEmail()==null || !owner.getEmail().equalsIgnoreCase(body.email().trim()))throw ApiException.notFound("订单号或下单邮箱不匹配");
        var session=request.getSession(false);Object active=session==null?null:session.getAttribute(CustomerService.SESSION_KEY);
        if(active instanceof Long customerId && !customerId.equals(owner.getId())) {
            Customer current=customers.requireCustomer(request);
            if(!owner.isAgentUnclaimed() || current.getEmail()!=null && !current.getEmail().equalsIgnoreCase(body.email()))
                throw ApiException.conflict("请使用下单账号登录后查看订单");
            String email = owner.getEmail();
            // Transfer this unclaimed identity's orders; never reset an existing account's password.
            owner.setEmail(null);
            db.flush();
            if(current.getEmail()==null)current.setEmail(email);
            db.createQuery("update ShopOrder o set o.customer = :current where o.customer = :owner")
                .setParameter("current",current).setParameter("owner",owner).executeUpdate();
            return json.createObjectNode().put("authenticated",true).put("orderId",body.orderId());
        }
        if(!owner.isAgentUnclaimed()) {
            if(!(active instanceof Long id) || !id.equals(owner.getId()))throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED,"该账号已接管，请使用密码登录");
        } else {
            if(body.password()==null || body.password().length()<8 || body.password().length()>128)throw ApiException.badRequest("密码须为 8 至 128 位");
            owner.setPasswordHash(PasswordHasher.hash(body.password()));owner.setAgentUnclaimed(false);
        }
        if(request.getSession(false)!=null)request.changeSessionId();
        request.getSession(true).setAttribute(CustomerService.SESSION_KEY,owner.getId());
        return json.createObjectNode().put("authenticated",true).put("orderId",body.orderId()).put("username",owner.getUsername());
    }
    public record AddressSelection(@NotNull @Positive Long addressId){}
    @PutMapping("/api/customer/shop-orders/{id}/address")
    public Object address(@PathVariable Long id,@Valid @RequestBody AddressSelection body,HttpServletRequest request){
        return commerce.completeAgentAddress(id,customers.requireCustomer(request).getId(),body.addressId());
    }
    public record Profile(@NotBlank @Pattern(regexp="^[\\p{L}\\p{N}_-]{3,32}$")String username,
        @NotBlank @Pattern(regexp="(?=.*[0-9])[0-9+() -]{6,30}")String phone,@Email @Size(max=254)String email){}
    @Transactional
    @PutMapping("/api/customer/profile")
    public ObjectNode profile(@Valid @RequestBody Profile body,HttpServletRequest request){
        sellers.findLockedById(1L).orElseThrow();Customer customer=customers.requireCustomer(request);
        customer.setUsername(body.username().trim());customer.setUsernameKey(body.username().trim().toLowerCase(Locale.ROOT));customer.setPhone(body.phone().trim());
        customer.setEmail(body.email()==null || body.email().isBlank()?null:body.email().trim().toLowerCase(Locale.ROOT));
        db.flush();return json.createObjectNode().put("username",customer.getUsername()).put("phone",customer.getPhone()).put("email",customer.getEmail());
    }
}
