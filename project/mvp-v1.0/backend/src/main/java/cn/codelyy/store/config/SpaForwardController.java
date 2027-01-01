package cn.codelyy.store.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaForwardController {
    @GetMapping({"/agent/cart/{id}", "/customer/shopping-agent", "/customer/claim", "/customer/shop-orders/{id}", "/seller/agent", "/seller/agent-products", "/seller/agent-test", "/seller/agent-chat", "/customization", "/seller/login", "/seller/dashboard", "/customer/login", "/customer/register", "/customer/account", "/customer/cart", "/customer/checkout", "/customer/favorites", "/customer/shop-orders", "/seller/shop-orders",
            "/customer/addresses", "/customer/shop-orders/{id}/pay", "/customer/shop-orders/{id}/after-sales", "/seller/after-sales"})
    public String forwardSellerPages() {
        return "forward:/index.html";
    }
}
