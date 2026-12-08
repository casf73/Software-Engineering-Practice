package cn.codelyy.store.api;
import cn.codelyy.store.api.ApiModels.*;
import cn.codelyy.store.service.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/customer") @Validated
public class CustomerController {
    private final CustomerService customers;
    public CustomerController(CustomerService customers){this.customers=customers;}
    private void establishSession(HttpServletRequest request,Long id){
        if(request.getSession(false)!=null)request.changeSessionId();
        request.getSession(true).setAttribute(CustomerService.SESSION_KEY,id);
    }
    @PostMapping("/register") @ResponseStatus(HttpStatus.CREATED)
    public CustomerSessionView register(@Valid @RequestBody CustomerRegisterRequest body,HttpServletRequest request){
        CustomerView customer=customers.register(body);establishSession(request,customer.id());return new CustomerSessionView(true,customer);
    }
    @PostMapping("/login")
    public CustomerSessionView login(@Valid @RequestBody CustomerLoginRequest body,HttpServletRequest request){
        CustomerView customer=customers.login(body);establishSession(request,customer.id());return new CustomerSessionView(true,customer);
    }
    @GetMapping("/session") public CustomerSessionView session(HttpServletRequest request){return customers.session(request);}
    @PostMapping("/logout") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request){var session=request.getSession(false);if(session!=null)session.removeAttribute(CustomerService.SESSION_KEY);}


}
