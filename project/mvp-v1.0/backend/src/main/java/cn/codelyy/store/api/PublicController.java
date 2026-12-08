package cn.codelyy.store.api;
import cn.codelyy.store.api.ApiModels.ProductView;
import cn.codelyy.store.service.StoreService;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/public")
public class PublicController {
    private final StoreService store;
    public PublicController(StoreService store) { this.store = store; }
    @GetMapping("/products/current")
    public ProductView currentProduct() { return store.currentProduct(); }
}
