package cn.codelyy.store.commerce;

import cn.codelyy.store.api.CommerceModels.*;
import cn.codelyy.store.domain.Customer;
import cn.codelyy.store.domain.Product;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name="shop_orders", uniqueConstraints=@UniqueConstraint(columnNames={"customer_id","request_id"}))
public class ShopOrder {
    public enum Status {
        PLACED, PENDING_PAYMENT, PAID, CONFIRMED, PREPARED, SHIPPING, COMPLETED, CANCELLED;

        Status next() {
            return switch (this) {
                case PLACED, PAID -> CONFIRMED;
                case PENDING_PAYMENT -> null;
                case CONFIRMED -> PREPARED;
                case PREPARED -> SHIPPING;
                case SHIPPING -> COMPLETED;
                case COMPLETED, CANCELLED -> null;
            };
        }
    }

    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="customer_id") Customer customer;
    @Column(name="request_id", nullable=false, length=64) String requestId;
    @Column(nullable=false, length=4096) String requestSignature;
    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(nullable=false, length=24) Status status;
    @Enumerated(EnumType.STRING) Channel channel;
    @Enumerated(EnumType.STRING) PaymentResult lastPaymentResult;
    @Column(length=64) String paymentReference;
    LocalDateTime paidAt;
    LocalDateTime refundedAt;
    @Column(precision=24, scale=2) BigDecimal refundedAmount;
    @Column(length=80) String deliveryRecipient;
    @Column(length=30) String deliveryPhone;
    @Column(length=200) String deliveryRegion;
    @Column(length=200) String deliveryDetail;
    @Enumerated(EnumType.STRING) Carrier carrier;
    @Column(length=64) String trackingNumber;
    LocalDateTime shippedAt;
    @Column(nullable=false, precision=24, scale=2) BigDecimal total = BigDecimal.ZERO;
    @Column(nullable=false) LocalDateTime createdAt;
    @ElementCollection @CollectionTable(name="shop_order_lines", joinColumns=@JoinColumn(name="order_id"))
    @OrderColumn(name="line_index") List<Line> items = new ArrayList<>();
    @ElementCollection @CollectionTable(name="shop_order_events", joinColumns=@JoinColumn(name="order_id"))
    @OrderColumn(name="event_index") List<Milestone> timeline = new ArrayList<>();

    @Column(length=12) String source;
    @Column(length=80) String checkoutSessionId;
    @Column(nullable=false, columnDefinition="boolean default false") boolean agentStockReserved;
    protected ShopOrder() {}

    ShopOrder(Customer customer, String requestId, String requestSignature) {
        this.customer = customer;
        this.requestId = requestId;
        this.requestSignature = requestSignature;
        createdAt = LocalDateTime.now();
        changeStatus(Status.PLACED);
    }

    void requirePayment(Channel channel, Address address) {
        this.channel = channel;
        deliveryRecipient = address.recipient();
        deliveryPhone = address.phone();
        deliveryRegion = address.region();
        deliveryDetail = address.detail();
        changeStatus(Status.PENDING_PAYMENT);
    }

    void changeStatus(Status next) {
        status = next;
        timeline.add(new Milestone(next, LocalDateTime.now()));
    }

    void addLine(Product product, int quantity, Design design) {
        items.add(new Line(product, quantity, design));
        total = total.add(product.getPrice().multiply(BigDecimal.valueOf(quantity)));
    }

    @Embeddable
    public static class Line {
        @Column(nullable=false) Long productId;
        @Column(nullable=false, length=80) String name;
        @Column(nullable=false, precision=12, scale=2) BigDecimal unitPrice;
        @Column(nullable=false) int quantity;
        @Column(length=20) String template;
        @Column(name="design_text", length=60) String text;
        @Column(length=20) String motif;
        @Column(length=20) String color;
        @Column(length=60) String artisanName;
        @Column(length=20) String motifLabel;
        @Column(length=20) String colorLabel;

        protected Line() {}

        Line(Product product, int quantity, Design design) {
            productId = product.getId();
            name = product.getName();
            unitPrice = product.getPrice();
            this.quantity = quantity;
            if (design != null) {
                template = design.template();
                text = design.text();
                motif = design.motif();
                color = design.color();
                artisanName = product.getArtisanName();
                motifLabel = design.motifLabel();
                colorLabel = design.colorLabel();
            }
        }

        Design design() {
            return template == null ? null : new Design(template, text, motif, color, motifLabel, colorLabel);
        }
    }

    @Embeddable
    public static class Milestone {
        @Enumerated(EnumType.STRING)
        @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
        @Column(name="event_status", nullable=false, length=24) Status status;
        @Column(name="event_time", nullable=false) LocalDateTime time;

        protected Milestone() {}
        Milestone(Status status, LocalDateTime time) { this.status = status; this.time = time; }
    }
}
