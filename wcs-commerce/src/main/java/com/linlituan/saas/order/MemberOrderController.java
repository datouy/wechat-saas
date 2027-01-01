package com.linlituan.saas.order;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/member/orders")
@PreAuthorize("hasRole('MEMBER')")
public class MemberOrderController {
    private final OrderService service;
    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final MemberRepository members;
    private final QrCodeService qrCodes;
    private final List<PaymentReconcilePort> reconcilePorts;

    public MemberOrderController(OrderService service, OrderRepository orders,
                                 OrderItemRepository items, MemberRepository members,
                                 QrCodeService qrCodes, List<PaymentReconcilePort> reconcilePorts) {
        this.service = service;
        this.orders = orders;
        this.items = items;
        this.members = members;
        this.qrCodes = qrCodes;
        this.reconcilePorts = reconcilePorts;
    }

    @PostMapping
    public ApiResponse<OrderDtos.OrderView> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody MemberOrderDtos.CreateRequest request) {
        TenantContext.Context context = TenantContext.require();
        Order order = service.createForMember(context.tenantId(), context.userId(), request, idempotencyKey);
        return ApiResponse.ok(toView(order));
    }

    @PostMapping("/quote")
    public ApiResponse<MemberOrderDtos.QuoteView> quote(
            @RequestParam(defaultValue = "false") boolean seckill,
            @Valid @RequestBody MemberOrderDtos.CreateRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.quoteForMember(context.tenantId(), context.userId(), request, seckill));
    }

    @GetMapping
    public ApiResponse<List<OrderDtos.OrderView>> list() {
        TenantContext.Context context = TenantContext.require();
        String memberName = members.findByIdAndTenantId(context.userId(), context.tenantId())
                .map(Member::getNickname).orElse("会员");
        List<Order> rows = orders.findByTenantIdAndMemberIdOrderByCreatedAtDesc(context.tenantId(), context.userId());
        Map<Long, List<OrderDtos.ItemView>> lines = rows.isEmpty() ? Map.of()
                : items.findByOrderIdIn(rows.stream().map(Order::getId).collect(java.util.stream.Collectors.toSet()))
                        .stream().collect(java.util.stream.Collectors.groupingBy(OrderItem::getOrderId,
                                java.util.stream.Collectors.mapping(i -> new OrderDtos.ItemView(i.getId(), i.getProductId(),
                                        i.getProductName(), i.getSkuId(), i.getSkuName(), i.getUnitPriceCent(),
                                        i.getQuantity(), i.getSubtotalCent()), java.util.stream.Collectors.toList())));
        return ApiResponse.ok(rows.stream().map(order -> withItems(order, memberName,
                lines.getOrDefault(order.getId(), List.of()))).toList());
    }

    private OrderDtos.OrderView withItems(Order order, String name, List<OrderDtos.ItemView> itemViews) {
        OrderDtos.OrderView base = toView(order, name);
        return new OrderDtos.OrderView(base.id(), base.orderNo(), base.status(), base.paymentMode(),
                base.goodsAmountCent(), base.shippingFeeCent(), base.payAmountCent(), base.refundedAmountCent(),
                base.refundProcessingAmountCent(), base.memberName(), base.logisticsCompany(), base.logisticsNo(),
                base.createdAt(), base.deliveredAt(), base.completedAt(), base.couponAmountCent(),
                base.marketingDiscountCent(), base.memberDiscountCent(), base.memberLevelName(), base.deliveryType(),
                base.pickupPointId(), base.pickupPointName(), base.pickupAddress(), base.receiverName(),
                base.receiverPhone(), base.deliveryAddress(), base.pickupCode(), base.remark(),
                base.pickupVerifiedAtText(), base.refundStatusSummary(), itemViews);
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderDtos.OrderDetail> detail(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        Order order = orders.findByIdAndTenantId(id, context.tenantId())
                .filter(item -> item.getMemberId().equals(context.userId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        List<OrderDtos.ItemView> itemViews = items.findByOrderId(order.getId()).stream()
                .map(item -> new OrderDtos.ItemView(item.getId(), item.getProductId(), item.getProductName(),
                        item.getSkuId(), item.getSkuName(), item.getUnitPriceCent(),
                        item.getQuantity(), item.getSubtotalCent()))
                .toList();
        String memberName = members.findByIdAndTenantId(context.userId(), context.tenantId())
                .map(Member::getNickname).orElse("会员");
        List<OrderDtos.RefundView> refundViews = service.refundsForOrder(context.tenantId(), id).stream()
                .map(r -> new OrderDtos.RefundView(r.getId(), r.getRefundNo(), r.getAmountCent(), r.getReason(), r.getStatus(), r.getCreatedAt(), r.getErrorMessage()))
                .toList();
        return ApiResponse.ok(new OrderDtos.OrderDetail(toView(order, memberName), itemViews, refundViews));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<OrderDtos.OrderView> cancel(@PathVariable Long id,
                                                   @RequestBody(required = false) java.util.Map<String, String> body) {
        TenantContext.Context context = TenantContext.require();
        Order order = orders.findByIdAndTenantId(id, context.tenantId())
                .filter(item -> item.getMemberId().equals(context.userId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        String reason = body == null || body.get("reason") == null || body.get("reason").isBlank()
                ? "用户主动取消订单" : body.get("reason");
        for (PaymentReconcilePort port : reconcilePorts) {
            try {
                port.reconcilePending(context.tenantId(), id);
            } catch (Exception ex) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_CHECK_FAILED",
                        "暂时无法确认支付状态，请稍后再试，避免误取消已付款订单");
            }
        }
        Order cancelled = service.cancel(context.tenantId(), id, reason);
        return ApiResponse.ok(toView(cancelled, "会员"));
    }

    @GetMapping("/{id}/pickup-qr")
    public ApiResponse<java.util.Map<String, String>> pickupQr(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        String code = service.pickupCode(context.tenantId(), context.userId(), id);
        return ApiResponse.ok(java.util.Map.of("code", code, "image", qrCodes.dataUrl(code, 420)));
    }

    private OrderDtos.OrderView toView(Order order) {
        String name = members.findById(order.getMemberId()).map(Member::getNickname).orElse("会员");
        return toView(order, name);
    }

    private OrderDtos.OrderView toView(Order order, String name) {
        return new OrderDtos.OrderView(order.getId(), order.getOrderNo(), order.getStatus(), order.getPaymentMode(),
                order.getGoodsAmountCent(), order.getShippingFeeCent(), order.getPayAmountCent(),
                order.getRefundedAmountCent(),
                order.getRefundProcessingAmountCent(), name,
                order.getLogisticsCompany(), order.getLogisticsNo(), order.getCreatedAt(), order.getDeliveredAt(),
                order.getCompletedAt(), order.getCouponAmountCent(), order.getMarketingDiscountCent(),
                order.getMemberDiscountCent(), order.getMemberLevelName(), order.getDeliveryType(), order.getPickupPointId(),
                order.getPickupPointName(), order.getPickupAddress(), order.getReceiverName(),
                order.getReceiverPhone(), order.getDeliveryAddress(), order.getPickupCode(),
                order.getRemark(), order.getPickupVerifiedAt() == null ? null : order.getPickupVerifiedAt().toString(),
                order.getStatus(), List.of());
    }
}

