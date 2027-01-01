package cn.codelyy.store.service;

import cn.codelyy.store.api.ApiException;
import cn.codelyy.store.api.ApiModels.*;
import cn.codelyy.store.domain.*;
import cn.codelyy.store.repository.ProductRepository;
import cn.codelyy.store.repository.CategoryRepository;
import cn.codelyy.store.repository.SellerAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class StoreService {
    private static final List<ProductStatus> LIVE_STATUSES = List.of(ProductStatus.ON_SALE);
    private final ProductRepository products;
    private final CategoryRepository categories;
    private final SellerAccountRepository seller;

    public StoreService(ProductRepository products, CategoryRepository categories, SellerAccountRepository seller) {
        this.products = products;
        this.categories=categories;this.seller=seller;
    }

    @Transactional(readOnly = true)
    public ProductView currentProduct() {
        return findLiveProduct().map(this::productView)
                .orElseThrow(() -> ApiException.notFound("当前没有在售商品"));
    }

    @Transactional
    public ProductView createProduct(ProductRequest request) {
        seller.findLockedById(1L).orElseThrow();
        Product product = new Product();
        applyProductRequest(product, request);
        product.setStatus(product.getStock()>0?ProductStatus.ON_SALE:ProductStatus.DELISTED);
        return productView(products.save(product));
    }

    @Transactional
    public ProductView updateCurrentProduct(ProductRequest request) { return updateProduct(null,request); }
    @Transactional public ProductView updateProduct(Long productId,ProductRequest request) {
        seller.findLockedById(1L).orElseThrow();
        Product product = lockProduct(productId);
        applyProductRequest(product, request);
        if (request.stock() != null) product.setOrderSoldOut(false);
        if(product.getStock()==0)closeProduct(product);
        return productView(product);
    }

    @Transactional
    public void delistCurrentProduct() { delistProduct(null); }
    @Transactional public void delistProduct(Long productId) {
        Product product = lockProduct(productId);
        if (product.getStatus() != ProductStatus.ON_SALE) {
            throw ApiException.conflict("只有在售商品可以主动下架");
        }
        product.setStatus(ProductStatus.DELISTED);
    }

    @Transactional(readOnly=true) public ProductView getProduct(Long id){
        Product p=products.findById(id).orElseThrow(()->ApiException.notFound("商品不存在"));
        if(p.getStatus()==ProductStatus.DELISTED)throw ApiException.notFound("商品已下架");
        return productView(p);
    }
    @Transactional(readOnly=true) public PageView<ProductView> catalog(String q,Long categoryId,int page,int size,boolean includeDelisted){
        return catalog(q,categoryId,page,size,includeDelisted,false);
    }
    @Transactional(readOnly=true) public PageView<ProductView> catalog(String q,Long categoryId,int page,int size,boolean includeDelisted,boolean customizable){
        String keyword=q==null?"":q.trim().toLowerCase(Locale.ROOT);
        var all=products.findAll().stream().filter(p->includeDelisted||LIVE_STATUSES.contains(p.getStatus()))
            .filter(p->!customizable||p.isCustomizable())
            .filter(p->keyword.isEmpty()||p.getName().toLowerCase(Locale.ROOT).contains(keyword)||p.getDescription()!=null&&org.springframework.web.util.HtmlUtils.htmlUnescape(p.getDescription().replaceAll("<[^>]*>"," ")).toLowerCase(Locale.ROOT).contains(keyword))
            .filter(p->categoryId==null||p.getCategory()!=null&&(categoryId.equals(p.getCategory().getId())||p.getCategory().getParent()!=null&&categoryId.equals(p.getCategory().getParent().getId())))
            .sorted(Comparator.comparing(Product::getId).reversed()).toList();
        return new PageView<>(all.stream().skip((long)page*size).limit(size).map(this::productView).toList(),all.size(),page,size);
    }
    @Transactional public ProductView relistProduct(Long id){
        Product p=lockProduct(id);
        if(p.getStatus()!=ProductStatus.DELISTED||p.getStock()<=0)throw ApiException.conflict("仅有库存的下架商品可重新上架");
        p.setOrderSoldOut(false);
        p.setStatus(ProductStatus.ON_SALE);return productView(p);
    }
    private void closeProduct(Product p){
        p.setStatus(ProductStatus.DELISTED);
    }
    private Optional<Product> findLiveProduct() {
        var live=products.findByStatusInOrderByCreatedAtDesc(LIVE_STATUSES);
        if(live.size()>1)throw ApiException.conflict("当前有多个商品，请使用带商品编号的接口");
        return live.stream().findFirst();
    }

    private Product lockProduct(Long id){
        if(id==null)return lockCurrentProduct();
        return products.findLockedById(id).orElseThrow(()->ApiException.notFound("商品不存在"));
    }
    private Product lockCurrentProduct() {
        Product current = findLiveProduct().orElseThrow(() -> ApiException.notFound("当前没有在售商品"));
        return products.findLockedById(current.getId()).orElseThrow(() -> ApiException.notFound("当前商品不存在"));
    }

    private void applyProductRequest(Product product, ProductRequest request) {
        if (request.price().compareTo(BigDecimal.ZERO) <= 0) throw ApiException.badRequest("商品价格必须大于 0");
        product.setName(request.name().trim());
        product.setPrice(request.price().setScale(2));
        String description=RichDescription.clean(request.description());
        if(description.length()>20000)throw ApiException.badRequest("格式化后的商品描述不能超过 20000 字符");
        product.setDescription(description);
        if(request.stock()!=null)product.setStock(request.stock());
        product.setCategory(request.categoryId()==null?null:categories.findById(request.categoryId()).orElseThrow(()->ApiException.notFound("分类不存在")));
        List<String> images = request.images() == null ? List.of() : request.images().stream()
                .map(String::trim).filter(value -> !value.isEmpty()).toList();
        if (images.size() > 9) throw ApiException.badRequest("商品图片最多上传 9 张");
        if (images.stream().anyMatch(image -> !image.matches("/uploads/[a-zA-Z0-9_-]+\\.(?:jpg|png)"))) {
            throw ApiException.badRequest("商品图片地址无效");
        }
        product.setImageUrls(String.join("|", images));
    }

    private ProductView productView(Product product) {
        return new ProductView(product.getId(), product.getName(), product.getPrice(), product.getDescription(),
                product.getImageUrls() == null || product.getImageUrls().isBlank()
                        ? List.of() : Arrays.stream(product.getImageUrls().split(Pattern.quote("|"))).toList(),
                product.getStatus(), product.getCreatedAt(), product.getStock(),product.getCategory()==null?null:product.getCategory().getId(),product.getCategory()==null?null:product.getCategory().getName(),product.getCategory()==null||product.getCategory().getParent()==null?null:product.getCategory().getParent().getId(),product.isCustomizable());
    }
}
