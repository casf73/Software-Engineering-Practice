package cn.codelyy.store.commerce;

import cn.codelyy.store.api.CommerceModels.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name="after_sales_cases", indexes=@Index(columnList="order_id,line_index"))
class AfterSalesCase {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="order_id") ShopOrder order;
    @Column(nullable=false, name="line_index") int lineIndex;
    @Column(nullable=false, length=80) String title;
    @Column(nullable=false, length=1000) String description;
    @Enumerated(EnumType.STRING) @Column(nullable=false) SupportStatus status;
    @Enumerated(EnumType.STRING) Resolution resolution;
    @Column(precision=24, scale=2) BigDecimal refundAmount;
    @ElementCollection @CollectionTable(name="after_sales_images", joinColumns=@JoinColumn(name="case_id"))
    @OrderColumn(name="image_index") @Lob @Column(name="image_data", nullable=false) List<String> images = new ArrayList<>();
    @ElementCollection @CollectionTable(name="after_sales_events", joinColumns=@JoinColumn(name="case_id"))
    @OrderColumn(name="event_index") List<Step> timeline = new ArrayList<>();

    protected AfterSalesCase() {}

    void move(SupportStatus next) {
        status = next;
        timeline.add(new Step(next, LocalDateTime.now()));
    }

    @Embeddable
    static class Step {
        @Enumerated(EnumType.STRING) @Column(name="event_status", nullable=false) SupportStatus status;
        @Column(name="event_time", nullable=false) LocalDateTime time;
        protected Step() {}
        Step(SupportStatus status, LocalDateTime time) { this.status = status; this.time = time; }
    }
}
