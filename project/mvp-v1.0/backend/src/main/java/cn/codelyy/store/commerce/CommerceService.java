package cn.codelyy.store.commerce;

import cn.codelyy.store.api.ApiException;
import cn.codelyy.store.api.ApiModels.PageView;
import cn.codelyy.store.api.CommerceModels.*;
import cn.codelyy.store.commerce.ShopOrder.Status;
import cn.codelyy.store.commerce.ShoppingEntry.Kind;
import cn.codelyy.store.domain.*;
import cn.codelyy.store.repository.ProductRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
@Transactional
public class CommerceService {
    private final EntityManager db;
    private final ProductRepository products;

    private final ObjectMapper mapper;
    private static final CustomOptions DEFAULT_OPTIONS = new CustomOptions(
            List.of("classic", "modern", "craft"),
            List.of(new CustomChoice("无", "none"), new CustomChoice("爱心", "heart"),
                    new CustomChoice("星星", "star"), new CustomChoice("枝叶", "leaf")),
            List.of(new CustomChoice("墨蓝", "ink"), new CustomChoice("玫瑰红", "rose"),
                    new CustomChoice("森林绿", "forest")),
            true, "");

    public CommerceService(EntityManager db, ProductRepository products,
                           ObjectMapper mapper) {
        this.db = db;
        this.products = products;
        this.mapper = mapper;
    }

    @Transactional(readOnly=true)
    public List<Item> cart(Long customerId) { return listEntries(customerId, Kind.CART); }

    @Transactional(readOnly=true)
    public List<Item> favorites(Long customerId) { return listEntries(customerId, Kind.FAVORITE); }

    public Item setQuantity(Long customerId, Long productId, int quantity) {
        Customer customer = lockCustomer(customerId);
        Product product = product(productId);
        var entry = entry(customerId, productId, Kind.CART);
        if (entry.isPresent()) {
            entry.get().quantity = quantity;
            return view(entry.get());
        }
        if (product.getStatus() != ProductStatus.ON_SALE) throw ApiException.conflict("只有在售商品可加入购物车");
        ShoppingEntry created = new ShoppingEntry(customer, product, Kind.CART, quantity);
        db.persist(created);
        return view(created);
    }

    public void removeCart(Long customerId, Long productId) {
        lockCustomer(customerId);
        entry(customerId, productId, Kind.CART).ifPresent(db::remove);
    }

    public void favorite(Long customerId, Long productId) {
        Customer customer = lockCustomer(customerId);
        addFavorite(customer, product(productId));
    }

    public void removeFavorite(Long customerId, Long productId) {
        lockCustomer(customerId);
        entry(customerId, productId, Kind.FAVORITE).ifPresent(db::remove);
    }

    public void moveToFavorites(Long customerId, List<Long> ids) {
        Customer customer = lockCustomer(customerId);
        List<ShoppingEntry> selected = selectedCart(customerId, uniqueIds(ids));
        for (ShoppingEntry row : selected) {
            addFavorite(customer, row.product);
            db.remove(row);
        }
    }

    public Order checkout(Long customerId, Checkout request) {
        Customer customer = lockCustomer(customerId);
        List<Long> ids = uniqueIds(request.productIds());
        String signature = "cart:" + ids + ":" + request.addressId() + ":" + request.channel();
        Optional<ShopOrder> existing = replay(customerId, request.requestId(), signature);
        if (existing.isPresent()) return view(existing.get());

        List<ShoppingEntry> selected = selectedCart(customerId, ids);
        var order = new ShopOrder(customer, request.requestId(), signature);
        order.requirePayment(request.channel(), address(customerId, request.addressId()).view());
        for (ShoppingEntry row : selected) {
            Product product = lockProduct(row.product.getId());
            requireStock(product, row.quantity);
            order.addLine(product, row.quantity, null);
            db.remove(row);
        }
        db.persist(order);
        return view(order);
    }

    public Order customCheckout(Long customerId, Long productId, CustomCheckout request) {
        Customer customer = lockCustomer(customerId);
        Design design = request.design();
        if (design.text().isBlank() && design.motif().equals("none"))
            throw ApiException.badRequest("请至少添加文字或图案");
        String signature = String.join(":", "custom", productId.toString(), design.template(),
                design.color(), design.motif(), request.addressId().toString(), request.channel().name(), design.text());
        Optional<ShopOrder> existing = replay(customerId, request.requestId(), signature);
        if (existing.isPresent()) return view(existing.get());

        Product product = lockProduct(productId);
        if (!product.isCustomizable()) throw ApiException.conflict("此商品未开放定制");
        CustomOptions options = options(product);
        if (!options.templates().contains(design.template()))
            throw ApiException.badRequest("该商品未开放此模板，请刷新后重新选择");
        CustomChoice motif = requiredChoice(options.motifs(), design.motif(), "图案");
        CustomChoice color = requiredChoice(options.colors(), design.color(), "配色");
        if (!options.allowText() && !design.text().isEmpty())
            throw ApiException.badRequest("该商品不接受定制文字");
        requireStock(product, 1);
        ShopOrder order = new ShopOrder(customer, request.requestId(), signature);
        order.requirePayment(request.channel(), address(customerId, request.addressId()).view());
        order.addLine(product, 1, new Design(design.template(), design.text(), motif.value(), color.value(),
                motif.label(), color.label()));
        db.persist(order);
        return view(order);
    }

    @Transactional(readOnly=true)
    public PageView<Order> orders(Long customerId, int page, int size) {
        String filter = customerId == null ? "" : " where o.customer.id = :id";
        var query = db.createQuery("select o from ShopOrder o" + filter + " order by o.id desc", ShopOrder.class);
        var count = db.createQuery("select count(o) from ShopOrder o" + filter, Long.class);
        if (customerId != null) {
            query.setParameter("id", customerId);
            count.setParameter("id", customerId);
        }
        List<ShopOrder> rows = query.setFirstResult(page * size).setMaxResults(size).getResultList();
        Map<Long, String> thumbnails = orderThumbnails(rows);
        return new PageView<>(rows.stream().map(order -> view(order, thumbnails)).toList(),
                count.getSingleResult(), page, size);
    }

    public Order advance(Long id, Status next) {
        ShopOrder order = lockOrder(id);
        if (order.status.next() != next) throw ApiException.conflict("订单只能按流程推进一步");
        if (next == Status.SHIPPING && order.channel != null)
            throw ApiException.conflict("请填写物流服务商和运单号后发货");
        order.changeStatus(next);
        return view(order);
    }

    public Order cancel(Long id, Long customerId) {
        ShopOrder order = lockOrder(id);
        if (customerId != null && !customerId.equals(order.customer.getId())) throw ApiException.notFound("订单不存在");
        if (order.status == Status.CANCELLED) return view(order);
        if (order.status == Status.COMPLETED || (customerId != null && order.status == Status.SHIPPING))
            throw ApiException.conflict("订单当前不可取消");
        if (order.status != Status.PENDING_PAYMENT || order.agentStockReserved) {
            var cases = supportCases(order.id);
            for (var line : sortedLines(order)) {
                int index = order.items.indexOf(line);
                int returned = (int) cases.stream().filter(s -> s.lineIndex == index && s.status == SupportStatus.COMPLETED
                        && s.resolution == Resolution.RETURN_REFUND).count();
                restoreStock(line.productId, line.quantity - returned);
            }
            if (order.paidAt != null) refund(order, order.total.subtract(refunded(order)));
            cases.stream().filter(s -> s.status != SupportStatus.COMPLETED && s.status != SupportStatus.CANCELLED)
                    .forEach(s -> s.move(SupportStatus.CANCELLED));
        }
        order.agentStockReserved = false;
        order.changeStatus(Status.CANCELLED);
        return view(order);
    }


    public Order createAgentOrder(Long customerId, String sessionId, java.util.Map<Long,Integer> quantities) {
        Customer customer = lockCustomer(customerId);
        ShopOrder order = new ShopOrder(customer, sessionId, "agent:" + sessionId);
        order.source = "AGENT";
        order.checkoutSessionId = sessionId;
        order.changeStatus(Status.PENDING_PAYMENT);
        for (Long productId : quantities.keySet().stream().sorted().toList()) {
            Product product = lockProduct(productId);
            int quantity = quantities.get(productId);
            reserve(product, quantity);
            order.addLine(product, quantity, null);
        }
        order.agentStockReserved = true;
        db.persist(order);
        db.flush();
        return view(order);
    }

    public Order completeAgentAddress(Long id, Long customerId, Long addressId) {
        ShopOrder order = lockOrder(id);
        checkOrderOwner(order, customerId);
        if (!"AGENT".equals(order.source) || order.status != Status.PENDING_PAYMENT)
            throw ApiException.conflict("只有待支付的智能体订单可补全地址");
        Address address = address(customerId, addressId).view();
        order.deliveryRecipient = address.recipient();
        order.deliveryPhone = address.phone();
        order.deliveryRegion = address.region();
        order.deliveryDetail = address.detail();
        return view(order);
    }

    public Customer agentOrderOwner(Long id) {
        ShopOrder order = lockOrder(id);
        if (!"AGENT".equals(order.source)) throw ApiException.notFound("智能体订单不存在");
        return order.customer;
    }

    @Transactional(readOnly=true)
    public Order order(Long id, Long customerId) {
        var order = db.find(ShopOrder.class, id);
        checkOrderOwner(order, customerId);
        return view(order);
    }

    private void checkOrderOwner(ShopOrder order, Long customerId) {
        if (order == null || customerId != null && !customerId.equals(order.customer.getId()))
            throw ApiException.notFound("订单不存在");
    }

    @Transactional(readOnly=true)
    public List<Address> addresses(Long customerId) {
        return addressRows(customerId).stream().map(ShippingAddress::view).toList();
    }

    private List<ShippingAddress> addressRows(Long customerId) {
        return db.createQuery("select a from ShippingAddress a where a.customer.id = :customer order by a.defaultAddress desc, a.id", ShippingAddress.class)
                .setParameter("customer", customerId).getResultList();
    }

    private ShippingAddress address(Long customerId, Long id) {
        ShippingAddress result = db.find(ShippingAddress.class, id);
        if (result == null || !customerId.equals(result.customer.getId())) throw ApiException.notFound("收货地址不存在");
        return result;
    }

    public Address saveAddress(Long customerId, Long id, AddressInput input) {
        var customer = lockCustomer(customerId);
        var all = addressRows(customerId);
        ShippingAddress row = id == null ? new ShippingAddress() : address(customerId, id);
        boolean selected = input.primary() || row.defaultAddress || all.isEmpty();
        if (selected) all.forEach(item -> item.defaultAddress = false);
        row.customer = customer;
        row.edit(input, selected);
        if (id == null) db.persist(row);
        return row.view();
    }

    public void deleteAddress(Long customerId, Long id) {
        lockCustomer(customerId);
        var row = address(customerId, id);
        if (row.defaultAddress) addressRows(customerId).stream().filter(a -> !a.id.equals(id)).findFirst()
                .ifPresent(a -> a.defaultAddress = true);
        db.remove(row);
    }

    public Order pay(Long id, Long customerId, Pay request) {
        var order = lockOrder(id);
        checkOrderOwner(order, customerId);
        if (order.paidAt != null && order.status != Status.CANCELLED) return view(order);
        if (order.status != Status.PENDING_PAYMENT) throw ApiException.conflict("该订单当前不可支付");
        if (!order.createdAt.plusHours(24).isAfter(LocalDateTime.now())) {
            return cancel(id, customerId);
        }
        if (order.source != null && order.source.equals("AGENT") && order.deliveryRecipient == null)
            throw ApiException.conflict("请先补全收货地址");
        if (order.channel == null && request.channel() == null) throw ApiException.badRequest("请选择支付方式");
        // 验收用模拟渠道；只有确认成功时才写支付流水并扣库存。
        if (request.result() == PaymentResult.SUCCESS) {
            if (!order.agentStockReserved) {
                for (var line : sortedLines(order)) reserve(lockProduct(line.productId), line.quantity);
            }
            order.paymentReference = "SIM-" + UUID.randomUUID();
            order.paidAt = LocalDateTime.now();
            order.changeStatus(Status.PAID);
        }
        if (request.channel() != null) order.channel = request.channel();
        order.lastPaymentResult = request.result();
        return view(order);
    }

    @Scheduled(fixedDelay=30_000)
    public void expirePendingOrders() {
        var cutoff = LocalDateTime.now().minusHours(24);
        var ids = db.createQuery("select o.id from ShopOrder o where o.status = :status and o.createdAt <= :cutoff order by o.id", Long.class)
                .setParameter("status", Status.PENDING_PAYMENT).setParameter("cutoff", cutoff).setMaxResults(100).getResultList();
        for (Long id : ids) {
            var order = lockOrder(id);
            if (order.status == Status.PENDING_PAYMENT && !order.createdAt.isAfter(cutoff)) cancel(id, null);
        }
    }

    public Order dispatch(Long id, Dispatch shipment) {
        var order = lockOrder(id);
        if (order.status != Status.PREPARED || order.paidAt == null)
            throw ApiException.conflict("只有已支付并备货完成的订单可以录入物流发货");
        order.carrier = shipment.carrier();
        order.trackingNumber = shipment.trackingNumber();
        order.shippedAt = LocalDateTime.now();
        order.changeStatus(Status.SHIPPING);
        return view(order);
    }

    private List<ShopOrder.Line> sortedLines(ShopOrder order) {
        return order.items.stream().sorted(Comparator.comparing(line -> line.productId)).toList();
    }

    private BigDecimal refunded(ShopOrder order) {
        return order.refundedAmount == null ? BigDecimal.ZERO : order.refundedAmount;
    }

    private void refund(ShopOrder order, BigDecimal amount) {
        if (amount.signum() <= 0) return;
        if (order.paidAt == null || refunded(order).add(amount).compareTo(order.total) > 0)
            throw ApiException.conflict("退款超出原支付金额");
        order.refundedAmount = refunded(order).add(amount);
        order.refundedAt = LocalDateTime.now();
    }

    private void restoreStock(Long productId, int quantity) {
        if (quantity <= 0) return;
        var product = lockProduct(productId);
        product.setStock(Math.addExact(product.getStock(), quantity));
        if (product.isOrderSoldOut()) {
            product.setStatus(ProductStatus.ON_SALE);
            product.setOrderSoldOut(false);
        }
    }

    public Support applySupport(Long id, Long customerId, SupportRequest request) {
        var order = lockOrder(id);
        checkOrderOwner(order, customerId);
        if (order.paidAt == null || order.status == Status.CANCELLED) throw ApiException.conflict("仅已支付且未取消的订单可申请售后");
        int line = request.lineIndex();
        if (line >= order.items.size()) throw ApiException.badRequest("订单明细不存在");
        long used = supportCases(id).stream().filter(s -> s.lineIndex == line && s.status != SupportStatus.CANCELLED).count();
        if (used >= order.items.get(line).quantity) throw ApiException.conflict("该商品没有剩余可申请售后的件数");
        request.images().forEach(this::validateSupportImage);
        var item = new AfterSalesCase();
        item.order = order;
        item.lineIndex = line;
        item.title = request.title().strip();
        item.description = request.description().strip();
        item.images.addAll(request.images());
        item.move(SupportStatus.SUBMITTED);
        db.persist(item);
        return supportView(item);
    }

    private void validateSupportImage(String data) {
        String[] parts = data.split(",", 2);
        boolean ok = false;
        if (parts.length == 2) try {
            byte[] bytes = Base64.getDecoder().decode(parts[1]);
            if (bytes.length <= 1024 * 1024 && bytes.length >= 12) {
                ok = switch (parts[0]) {
                    case "data:image/png;base64" -> bytes[0] == (byte) 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
                    case "data:image/jpeg;base64" -> bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xd8 && bytes[2] == (byte) 0xff;
                    case "data:image/webp;base64" -> new String(bytes, 0, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("RIFF")
                            && new String(bytes, 8, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("WEBP");
                    default -> false;
                };
            }
        } catch (IllegalArgumentException ignored) { /* 无效的 Base64 */ }
        if (!ok) throw ApiException.badRequest("售后图片须为 PNG、JPEG 或 WebP，且单张不超过 1 MB");
    }

    private List<AfterSalesCase> supportCases(Long orderId) {
        return db.createQuery("select a from AfterSalesCase a where a.order.id = :id order by a.id desc", AfterSalesCase.class)
                .setParameter("id", orderId).getResultList();
    }

    @Transactional(readOnly=true)
    public List<Support> orderSupport(Long orderId, Long customerId) {
        checkOrderOwner(db.find(ShopOrder.class, orderId), customerId);
        return supportCases(orderId).stream().map(this::supportView).toList();
    }

    @Transactional(readOnly=true)
    public PageView<Support> allSupport(int page, int size) {
        var items = db.createQuery("select a from AfterSalesCase a join fetch a.order order by a.id desc", AfterSalesCase.class)
                .setFirstResult(page * size).setMaxResults(size).getResultList().stream().map(this::supportView).toList();
        var count = db.createQuery("select count(a) from AfterSalesCase a", Long.class).getSingleResult();
        return new PageView<>(items, count, page, size);
    }

    public Support handleSupport(Long id, SupportUpdate request) {
        Long orderId = db.createQuery("select a.order.id from AfterSalesCase a where a.id = :id", Long.class)
                .setParameter("id", id).getResultStream().findFirst().orElseThrow(() -> ApiException.notFound("售后单不存在"));
        var order = lockOrder(orderId);
        var item = db.find(AfterSalesCase.class, id);
        if (order.status == Status.CANCELLED) throw ApiException.conflict("订单已取消");
        switch (request.action()) {
            case ACCEPT -> moveSupport(item, SupportStatus.SUBMITTED, SupportStatus.NEGOTIATING);
            case REQUIRE_RETURN -> moveSupport(item, SupportStatus.NEGOTIATING, SupportStatus.WAITING_RETURN);
            case RECEIVE -> moveSupport(item, SupportStatus.WAITING_RETURN, SupportStatus.RECEIVED);
            case FINISH -> {
                var result = request.resolution();
                if (result == null) throw ApiException.badRequest("请选择处理结果");
                var expected = result == Resolution.REFUND ? SupportStatus.NEGOTIATING : SupportStatus.RECEIVED;
                moveSupport(item, expected, SupportStatus.COMPLETED);
                item.resolution = result;
                var line = order.items.get(item.lineIndex);
                if (result == Resolution.RETURN_REFUND) restoreStock(line.productId, 1);
                if (result != Resolution.EXCHANGE) {
                    refund(order, line.unitPrice);
                    item.refundAmount = line.unitPrice;
                }
            }
        }
        return supportView(item);
    }

    private void moveSupport(AfterSalesCase item, SupportStatus expected, SupportStatus next) {
        if (item.status != expected) throw ApiException.conflict("当前售后状态不允许此操作");
        item.move(next);
    }

    private Support supportView(AfterSalesCase item) {
        var order = item.order;
        var line = order.items.get(item.lineIndex);
        return new Support(item.id, order.id, item.lineIndex, line.name, line.unitPrice, order.customer.getUsername(),
                item.title, item.description, List.copyOf(item.images), item.status, item.resolution, item.refundAmount,
                item.refundAmount == null ? null : order.channel,
                item.timeline.stream().map(step -> new SupportEvent(step.status, step.time)).toList());
    }

    public CustomSettings configure(Long id, CustomSettings settings) {
        Product product = lockProduct(id);
        product.setCustomizable(settings.customizable());
        product.setArtisanName(clean(settings.artisanName()));
        product.setArtisanBio(clean(settings.artisanBio()));
        if (product.getArtisanName().isEmpty() && !product.getArtisanBio().isEmpty())
            throw ApiException.badRequest("填写介绍时请填写匠人名称");
        if (settings.options() != null) {
            CustomOptions options = normalizeOptions(settings.options());
            try { product.setCustomizationOptions(mapper.writeValueAsString(options)); }
            catch (JsonProcessingException e) { throw new IllegalStateException("无法保存定制选项", e); }
        }
        return settings(product);
    }

    @Transactional(readOnly=true)
    public CustomSettings customization(Long id) {
        Product product = product(id);
        if (product.getStatus() == ProductStatus.DELISTED) throw ApiException.notFound("商品已下架");
        return settings(product);
    }

    @Transactional(readOnly=true)
    public CustomSettings sellerCustomization(Long id) { return settings(product(id)); }

    private void requireStock(Product product, int quantity) {
        if (product.getStatus() != ProductStatus.ON_SALE || product.getStock() < quantity)
            throw ApiException.conflict("商品库存不足或不可购买：" + product.getName());
    }

    private void reserve(Product product, int quantity) {
        requireStock(product, quantity);
        product.setStock(product.getStock() - quantity);
        if (product.getStock() == 0) {
            product.setStatus(ProductStatus.DELISTED);
            product.setOrderSoldOut(true);
        }
    }

    private List<Long> uniqueIds(List<Long> ids) {
        // Prevent oversized SQL/request signatures without imposing a cart quantity limit.
        var sorted = ids.stream().distinct().sorted().toList();
        if (ids.size() != sorted.size() || sorted.size() > 100)
            throw ApiException.badRequest("请选择不重复的商品，单次最多100种");
        return sorted;
    }

    private List<ShoppingEntry> selectedCart(Long customerId, List<Long> ids) {
        return ids.stream().map(id -> entry(customerId, id, Kind.CART)
                .orElseThrow(() -> ApiException.conflict("所选商品已不在购物车"))).toList();
    }

    private Optional<ShopOrder> replay(Long customerId, String requestId, String signature) {
        var existing = db.createQuery("select o from ShopOrder o where o.customer.id = :id and o.requestId = :key", ShopOrder.class)
                .setParameter("id", customerId).setParameter("key", requestId).getResultStream().findFirst();
        if (existing.isPresent() && !existing.get().requestSignature.equals(signature))
            throw ApiException.conflict("提交编号已用于另一笔订单");
        return existing;
    }

    private Customer lockCustomer(Long id) {
        Customer customer = db.find(Customer.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (customer == null) throw ApiException.notFound("客户不存在");
        return customer;
    }

    private ShopOrder lockOrder(Long id) {
        ShopOrder order = db.find(ShopOrder.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (order == null) throw ApiException.notFound("订单不存在");
        return order;
    }

    private Product lockProduct(Long id) {
        // Cart queries may already have loaded a reference. Refresh under the same lock used by the intent flow.
        Product product = products.findLockedById(id).orElseThrow(() -> ApiException.notFound("商品不存在"));
        db.refresh(product, LockModeType.PESSIMISTIC_WRITE);
        return product;
    }

    private Product product(Long id) {
        return products.findById(id).orElseThrow(() -> ApiException.notFound("商品不存在"));
    }

    private Optional<ShoppingEntry> entry(Long customerId, Long productId, Kind kind) {
        return db.createQuery("select e from ShoppingEntry e where e.customer.id = :id and e.product.id = :product and e.kind = :kind", ShoppingEntry.class)
                .setParameter("id", customerId).setParameter("product", productId).setParameter("kind", kind)
                .getResultStream().findFirst();
    }

    private List<Item> listEntries(Long customerId, Kind kind) {
        return db.createQuery("select e from ShoppingEntry e join fetch e.product where e.customer.id = :id and e.kind = :kind order by e.id desc", ShoppingEntry.class)
                .setParameter("id", customerId).setParameter("kind", kind).getResultList().stream().map(this::view).toList();
    }

    private void addFavorite(Customer customer, Product product) {
        if (entry(customer.getId(), product.getId(), Kind.FAVORITE).isEmpty())
            db.persist(new ShoppingEntry(customer, product, Kind.FAVORITE, null));
    }

    private Item view(ShoppingEntry row) {
        Product product = row.product;
        return new Item(product.getId(), product.getName(), product.getPrice(), product.getStock(),
                product.getStatus(), row.quantity, firstImage(product.getImageUrls()));
    }

    private String firstImage(String images) {
        if (images == null) return null;
        int separator = images.indexOf('|');
        String thumbnail = separator < 0 ? images : images.substring(0, separator);
        return thumbnail.isBlank() ? null : thumbnail;
    }

    private Map<Long, String> orderThumbnails(List<ShopOrder> orders) {
        List<Long> productIds = orders.stream().flatMap(order -> order.items.stream())
                .map(line -> line.productId).distinct().toList();
        Map<Long, String> thumbnails = new HashMap<>();
        if (!productIds.isEmpty()) {
            for (Product product : products.findAllById(productIds)) {
                thumbnails.put(product.getId(), firstImage(product.getImageUrls()));
            }
        }
        return thumbnails;
    }

    private Order view(ShopOrder order) {
        return view(order, orderThumbnails(List.of(order)));
    }

    private Order view(ShopOrder order, Map<Long, String> thumbnails) {
        return new Order(order.id, order.status, order.total, order.createdAt, order.customer.getUsername(),
                order.items.stream().map(line -> new OrderLine(line.productId, line.name, line.unitPrice,
                        line.quantity, line.design(), line.artisanName, thumbnails.get(line.productId))).toList(),
                order.timeline.stream().map(event -> new Event(event.status, event.time)).toList(),
                order.status == Status.PENDING_PAYMENT || order.channel != null ? order.createdAt.plusHours(24) : null,
                order.deliveryRecipient == null ? null : new Delivery(order.deliveryRecipient, order.deliveryPhone, order.deliveryRegion, order.deliveryDetail),
                order.channel == null ? null : new Payment(order.channel, order.total, order.paymentReference,
                        order.paidAt, order.lastPaymentResult, refunded(order), order.refundedAt),
                order.carrier == null ? null : new Shipment(order.carrier, order.trackingNumber, order.shippedAt), order.source == null ? "WEB" : order.source, order.checkoutSessionId);
    }

    private CustomSettings settings(Product product) {
        return new CustomSettings(product.isCustomizable(), clean(product.getArtisanName()),
                clean(product.getArtisanBio()), options(product));
    }

    private CustomOptions options(Product product) {
        String saved = product.getCustomizationOptions();
        if (saved == null) return DEFAULT_OPTIONS;
        try { return mapper.readValue(saved, CustomOptions.class); }
        catch (JsonProcessingException e) { throw new IllegalStateException("无法读取定制选项", e); }
    }

    private CustomOptions normalizeOptions(CustomOptions options) {
        List<CustomChoice> motifs = normalizeChoices(options.motifs(), false);
        List<CustomChoice> colors = normalizeChoices(options.colors(), true);
        if (!options.allowText() && motifs.stream().allMatch(choice -> choice.value().equals("none")))
            throw ApiException.badRequest("关闭定制文字时，请至少提供一种实际图案");
        return new CustomOptions(options.templates().stream().distinct().toList(), motifs, colors,
                options.allowText(), clean(options.textHint()));
    }

    private List<CustomChoice> normalizeChoices(List<CustomChoice> choices, boolean colors) {
        Set<String> values = new HashSet<>();
        List<CustomChoice> result = new ArrayList<>();
        for (CustomChoice choice : choices) {
            String value = choice.value().strip();
            if (colors) {
                value = value.toLowerCase(Locale.ROOT);
                if (!value.matches("ink|rose|forest|#[0-9a-f]{6}"))
                    throw ApiException.badRequest("配色请填写六位十六进制色值，例如 #21583d");
            } else if (value.isEmpty() || value.indexOf(':') >= 0 || value.codePoints().anyMatch(Character::isISOControl)) {
                throw ApiException.badRequest("图案不能为空，也不能包含冒号或控制字符");
            }
            if (!values.add(value)) throw ApiException.badRequest("同一商品的图案或配色不能重复");
            result.add(new CustomChoice(choice.label().strip(), value));
        }
        return result;
    }

    private CustomChoice requiredChoice(List<CustomChoice> choices, String value, String field) {
        return choices.stream().filter(choice -> choice.value().equals(value)).findFirst()
                .orElseThrow(() -> ApiException.badRequest("该商品未开放此" + field + "，请刷新后重新选择"));
    }

    private String clean(String value) { return value == null ? "" : value.strip(); }
}
