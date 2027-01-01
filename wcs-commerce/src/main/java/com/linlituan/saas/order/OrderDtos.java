package com.linlituan.saas.order;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class OrderDtos {
    private OrderDtos() {
    }

    public record DeliverRequest(
            @NotBlank(message = "请选择物流公司") @Size(max = 50, message = "物流公司名称过长") String company,
            @NotBlank(message = "请输入物流单号") @Size(max = 64, message = "物流单号过长") String trackingNo) {
    }

    public record BulkDeliverItem(Long orderId,
                                  @NotBlank(message = "请选择物流公司") @Size(max = 50, message = "物流公司名称过长") String company,
                                  @NotBlank(message = "请输入物流单号") @Size(max = 64, message = "物流单号过长") String trackingNo) {
    }

    public record RefundRequest(@Positive(message = "退款金额必须大于 0") Long amountCent, String reason, Boolean restoreStock) {
        public RefundRequest(Long amountCent, String reason) {
            this(amountCent, reason, null);
        }
    }

    public record OrderView(Long id, String orderNo, String status, String paymentMode,
                            Long goodsAmountCent, Long shippingFeeCent, Long payAmountCent, Long refundedAmountCent,
                            Long refundProcessingAmountCent,
                            String memberName, String logisticsCompany, String logisticsNo,
                            Instant createdAt, Instant deliveredAt, Instant completedAt,
                            Long couponAmountCent, Long marketingDiscountCent, Long memberDiscountCent,
                            String memberLevelName, String deliveryType, Long pickupPointId,
                            String pickupPointName, String pickupAddress, String receiverName,
                            String receiverPhone, String deliveryAddress, String pickupCode,
                            String remark, String pickupVerifiedAtText, String refundStatusSummary,
                            List<ItemView> items) {
        public OrderView(Long id, String orderNo, String status, String paymentMode,
                         Long goodsAmountCent, Long shippingFeeCent, Long payAmountCent, Long refundedAmountCent,
                         Long refundProcessingAmountCent,
                         String memberName, String logisticsCompany, String logisticsNo,
                         Instant createdAt, Instant deliveredAt, Instant completedAt,
                         Long couponAmountCent, Long marketingDiscountCent, Long memberDiscountCent,
                         String memberLevelName, String deliveryType, Long pickupPointId,
                         String pickupPointName, String pickupAddress, String receiverName,
                         String receiverPhone, String deliveryAddress, String pickupCode) {
            this(id, orderNo, status, paymentMode, goodsAmountCent, shippingFeeCent, payAmountCent,
                    refundedAmountCent, refundProcessingAmountCent, memberName, logisticsCompany, logisticsNo,
                    createdAt, deliveredAt, completedAt, couponAmountCent, marketingDiscountCent,
                    memberDiscountCent, memberLevelName, deliveryType, pickupPointId, pickupPointName,
                    pickupAddress, receiverName, receiverPhone, deliveryAddress, pickupCode, null, null, null, List.of());
        }
    }

    public record ItemView(Long id, Long productId, String productName, Long skuId, String skuName, Long unitPriceCent,
                           Integer quantity, Long subtotalCent) {
    }

    public record RefundView(Long id, String refundNo, Long amountCent, String reason,
                             String status, Instant createdAt, String errorMessage) {
        public RefundView(Long id, String refundNo, Long amountCent, String reason,
                          String status, Instant createdAt) {
            this(id, refundNo, amountCent, reason, status, createdAt, null);
        }
    }

    public record OrderDetail(OrderView order, List<ItemView> items, List<RefundView> refunds) {
    }
}

