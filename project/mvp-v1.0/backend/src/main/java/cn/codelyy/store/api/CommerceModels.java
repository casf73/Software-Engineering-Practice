package cn.codelyy.store.api;

import cn.codelyy.store.domain.ProductStatus;
import cn.codelyy.store.commerce.ShopOrder.Status;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class CommerceModels {
    private CommerceModels() {}

    public record Quantity(@NotNull @Positive Integer quantity) {}
    public record Selection(@NotEmpty List<@NotNull @Positive Long> productIds) {}
    public record Checkout(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,64}") String requestId,
                           @NotEmpty List<@NotNull @Positive Long> productIds,
                           @NotNull @Positive Long addressId, @NotNull Channel channel) {}
    public record Design(@NotBlank @Pattern(regexp="classic|modern|craft") String template,
                         @NotNull @Size(max=60) String text,
                         @NotBlank @Size(max=12) String motif,
                         @NotBlank @Pattern(regexp="ink|rose|forest|#[0-9A-Fa-f]{6}") String color,
                         @JsonInclude(JsonInclude.Include.NON_NULL) String motifLabel,
                         @JsonInclude(JsonInclude.Include.NON_NULL) String colorLabel) {}
    public record CustomCheckout(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,64}") String requestId,
                                 @NotNull @Valid Design design, @NotNull @Positive Long addressId,
                                 @NotNull Channel channel) {}
    public enum Channel { BANK_CARD, CREDIT_CARD, ALIPAY, WECHAT }
    public enum PaymentResult { SUCCESS, FAILED, UNCONFIRMED }
    public enum Carrier { SF, JD, ZTO, YTO }
    public record Pay(@NotNull PaymentResult result, Channel channel) {}
    public record AddressInput(
            @NotBlank(message = "请填写收货人姓名") @Size(max = 80, message = "收货人姓名不能超过 80 个字符") String recipient,
            @NotBlank(message = "请填写手机号") @Pattern(regexp = "(?=.*[0-9])[0-9+() -]{6,30}",
                    message = "手机号格式不正确，请检查号码（例如 13800138000）") String phone,
            @NotBlank(message = "请填写所在地区") @Size(max = 200, message = "所在地区不能超过 200 个字符") String region,
            @NotBlank(message = "请填写详细地址") @Size(max = 200, message = "详细地址不能超过 200 个字符") String detail,
            boolean primary) {}
    public record Address(Long id, String recipient, String phone, String region, String detail, boolean primary) {}
    public record Delivery(String recipient, String phone, String region, String detail) {}
    public record Dispatch(@NotNull Carrier carrier,
            @NotBlank @Pattern(regexp="[A-Za-z0-9-]{4,64}") String trackingNumber) {}
    public record Shipment(Carrier carrier, String trackingNumber, LocalDateTime shippedAt) {}
    public record Payment(Channel channel, BigDecimal amount, String reference, LocalDateTime paidAt,
                          PaymentResult lastResult, BigDecimal refundedAmount, LocalDateTime refundedAt) {}
    public enum SupportStatus { SUBMITTED, NEGOTIATING, WAITING_RETURN, RECEIVED, COMPLETED, CANCELLED }
    public enum Resolution { REFUND, RETURN_REFUND, EXCHANGE }
    public enum SupportAction { ACCEPT, REQUIRE_RETURN, RECEIVE, FINISH }
    public record SupportUpdate(@NotNull SupportAction action, Resolution resolution) {}
    public record SupportRequest(@NotNull @PositiveOrZero Integer lineIndex,
            @NotBlank @Size(max=80) String title, @NotBlank @Size(max=1000) String description,
            @NotEmpty @Size(max=3) List<@NotBlank @Size(max=1398130) String> images) {}
    public record SupportEvent(SupportStatus status, LocalDateTime time) {}
    public record Support(Long id, Long orderId, int lineIndex, String productName, BigDecimal unitPrice, String customer,
            String title, String description, List<String> images, SupportStatus status, Resolution resolution,
            BigDecimal refundAmount, Channel refundChannel, List<SupportEvent> timeline) {}
    public record CustomSettings(boolean customizable, @Size(max=60) String artisanName,
                                 @Size(max=500) String artisanBio,
                                 @Valid CustomOptions options) {}
    public record CustomOptions(
            @NotEmpty @Size(max=3) List<@NotNull @Pattern(regexp="classic|modern|craft") String> templates,
            @NotEmpty @Size(max=12) List<@NotNull @Valid CustomChoice> motifs,
            @NotEmpty @Size(max=12) List<@NotNull @Valid CustomChoice> colors,
            boolean allowText, @Size(max=100) String textHint) {}
    public record CustomChoice(@NotBlank @Size(max=20) String label,
                               @NotBlank @Size(max=12) String value) {}
    public record Advance(@NotNull Status status) {}
    public record Item(Long productId, String name, BigDecimal price, int stock, ProductStatus status,
                       Integer quantity, String thumbnailUrl) {}
    public record OrderLine(Long productId, String name, BigDecimal unitPrice, int quantity,
                            Design design, String artisanName, String thumbnailUrl) {}
    public record Event(Status status, LocalDateTime time) {}
    public record Order(Long id, Status status, BigDecimal total, LocalDateTime createdAt, String customer,
                        List<OrderLine> items, List<Event> timeline, LocalDateTime paymentDueAt,
                        Delivery delivery, Payment payment, Shipment shipment, String source, String checkoutSessionId) {}
}
