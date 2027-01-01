package com.linlituan.saas.order;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.PageResponse;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.security.PermissionService;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/orders")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
@com.linlituan.saas.common.RequirePermission({"order.manage", "order.fulfill"})
public class OrderController {
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter CSV_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(SHANGHAI);
    private static final Map<String, String> STATUS_CN = Map.of(
            "PENDING", "待支付", "PAID", "待履约", "DELIVERING", "配送中",
            "COMPLETED", "已完成", "REFUNDED", "已退款", "CANCELLED", "已取消");

    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final OrderRefundRepository refunds;
    private final MemberRepository members;
    private final OrderService service;
    private final PermissionService permissions;
    private final OrderQueryService queries;
    private final List<PaymentReconcilePort> reconcilePorts;

    public OrderController(OrderRepository orders, OrderItemRepository orderItems, OrderRefundRepository refunds,
                           MemberRepository members, OrderService service, PermissionService permissions,
                           OrderQueryService queries, List<PaymentReconcilePort> reconcilePorts) {
        this.orders = orders;
        this.orderItems = orderItems;
        this.refunds = refunds;
        this.members = members;
        this.service = service;
        this.permissions = permissions;
        this.queries = queries;
        this.reconcilePorts = reconcilePorts;
    }

    @GetMapping
    public ApiResponse<PageResponse<OrderDtos.OrderView>> list(@RequestParam(required = false) String status,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) String deliveryType,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        Long tenantId = TenantContext.require().tenantId();
        TenantContext.Context context = TenantContext.require();
        Long storeId = permissions.currentStoreId(tenantId, context.userId(), context.role());
        Page<Order> result = queries.search(tenantId, storeId, status, deliveryType, keyword, page, size);
        List<OrderDtos.OrderView> views = toViews(result.getContent(), true);
        return ApiResponse.ok(PageResponse.of(views, result.getTotalElements(), result.getTotalPages(),
                result.getNumber(), result.getSize()));
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderDtos.OrderDetail> detail(@PathVariable Long id) {
        Long tenantId = TenantContext.require().tenantId();
        assertScope(id);
        Order order = orders.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        List<OrderDtos.ItemView> items = toItemViews(List.of(order)).get(order.getId());
        List<OrderDtos.RefundView> refundRows = refunds.findByTenantIdAndOrderIdOrderByCreatedAtDesc(tenantId, id).stream()
                .map(this::toRefundView)
                .toList();
        String memberName = members.findByIdAndTenantId(order.getMemberId(), tenantId)
                .map(Member::getNickname).orElse("未知会员");
        return ApiResponse.ok(new OrderDtos.OrderDetail(toView(order, memberName, items, refundRows),
                items == null ? List.of() : items, refundRows));
    }

    /** Allows a manager or fulfilment worker to double-check WeChat for a "still unpaid" order. */
    @PostMapping("/{id}/sync-payment")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<OrderDtos.OrderView> syncPayment(@PathVariable Long id) {
        assertScope(id);
        Long tenantId = TenantContext.require().tenantId();
        for (PaymentReconcilePort port : reconcilePorts) {
            port.reconcilePending(tenantId, id);
        }
        Order order = orders.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        List<OrderDtos.ItemView> items = orderItems.findByOrderId(order.getId()).stream().map(this::toItemView).toList();
        List<OrderDtos.RefundView> refundRows = service.refundsForOrder(tenantId, id).stream().map(this::toRefundView).toList();
        return ApiResponse.ok(toView(order, memberName(order.getMemberId(), tenantId), items, refundRows));
    }

    @PostMapping("/{id}/pay")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("order.manage")
    public ApiResponse<OrderDtos.OrderView> pay(@PathVariable Long id) {
        assertScope(id);
        Long tenantId = TenantContext.require().tenantId();
        Order order = orders.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (!"MOCK".equals(order.getPaymentMode()) && !"WECHAT_MOCK".equals(order.getPaymentMode())) {
            throw new ApiException(HttpStatus.CONFLICT, "REAL_PAYMENT_REQUIRED",
                    "真实支付订单必须通过微信支付结果确认，可点击“核对支付状态”向微信查单");
        }
        return ApiResponse.ok(toView(service.pay(tenantId, id)));
    }

    @PostMapping("/{id}/deliver")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<OrderDtos.OrderView> deliver(@PathVariable Long id,
                                                    @Valid @RequestBody OrderDtos.DeliverRequest request) {
        assertScope(id);
        return ApiResponse.ok(toView(service.deliver(TenantContext.require().tenantId(), id, request)));
    }

    @PostMapping("/bulk-deliver")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<List<OrderDtos.OrderView>> bulkDeliver(
            @Valid @RequestBody List<OrderDtos.BulkDeliverItem> rows) {
        if (rows != null) rows.stream().filter(java.util.Objects::nonNull)
                .map(OrderDtos.BulkDeliverItem::orderId)
                .filter(java.util.Objects::nonNull).forEach(this::assertScope);
        return ApiResponse.ok(toViews(service.bulkDeliver(TenantContext.require().tenantId(), rows)));
    }

    @PostMapping("/{id}/pickup-verify")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<OrderDtos.OrderView> pickupVerify(@PathVariable Long id,
                                                         @RequestBody Map<String, String> body) {
        String code = body == null ? "" : body.getOrDefault("code", "");
        assertScope(id);
        return ApiResponse.ok(toView(service.verifyPickup(TenantContext.require().tenantId(), id, code)));
    }

    @PostMapping("/pickup-verify-code")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<OrderDtos.OrderView> pickupVerifyByCode(@RequestBody Map<String, String> body) {
        String code = body == null ? "" : body.getOrDefault("code", "");
        TenantContext.Context context = TenantContext.require();
        Order target = orders.findByTenantIdAndPickupCode(context.tenantId(), code.trim().toUpperCase())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PICKUP_CODE", "未找到对应自提订单"));
        assertScope(target.getId());
        return ApiResponse.ok(toView(service.verifyPickup(context.tenantId(), target.getId(), code)));
    }

    @GetMapping("/export.csv")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("order.manage")
    public ResponseEntity<byte[]> exportCsv(@RequestParam(required = false) String status,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String deliveryType) {
        Long tenantId = TenantContext.require().tenantId();
        TenantContext.Context context = TenantContext.require();
        Long storeId = permissions.currentStoreId(tenantId, context.userId(), context.role());
        List<Order> rows = queries.search(tenantId, storeId, status, deliveryType, keyword, 1, 100).getContent();
        Map<Long, List<OrderDtos.ItemView>> itemsByOrder = toItemViews(rows);
        Map<Long, String> memberNames = memberNames(rows, tenantId);

        StringBuilder csv = new StringBuilder("\uFEFF订单号,下单时间,客户昵称,取货或收货电话,配送方式,自提点或收货地址,自提码,商品明细,订单备注,订单状态,商品金额(元),运费(元),优惠合计(元),实付(元),已退款(元),支付渠道,物流公司,物流单号\n");
        for (Order row : rows) {
            String memberName = memberNames.getOrDefault(row.getMemberId(), "");
            List<OrderDtos.ItemView> itemLines = itemsByOrder.getOrDefault(row.getId(), List.of());
            String goodsSummary = itemLines.stream()
                    .map(i -> i.productName() + (i.skuName() == null || i.skuName().isBlank() || "默认规格".equals(i.skuName()) ? "" : "(" + i.skuName() + ")")
                            + " x" + i.quantity()).collect(Collectors.joining("；"));
            String address = "PICKUP".equals(row.getDeliveryType())
                    ? String.valueOf(row.getPickupPointName() == null ? "" : row.getPickupPointName())
                    : String.valueOf(row.getDeliveryAddress() == null ? "" : row.getDeliveryAddress());
            long discount = nz(row.getCouponAmountCent()) + nz(row.getMarketingDiscountCent()) + nz(row.getMemberDiscountCent());
            csv.append(csv(row.getOrderNo())).append(',')
                    .append(csv(row.getCreatedAt() == null ? "" : CSV_TIME.format(row.getCreatedAt()))).append(',')
                    .append(csv(memberName)).append(',')
                    .append(csv(row.getReceiverPhone())).append(',')
                    .append(csv("PICKUP".equals(row.getDeliveryType()) ? "社区自提" : "送货上门")).append(',')
                    .append(csv(address)).append(',')
                    .append(csv(row.getPickupCode())).append(',')
                    .append(csv(goodsSummary)).append(',')
                    .append(csv(row.getRemark())).append(',')
                    .append(csv(STATUS_CN.getOrDefault(row.getStatus(), row.getStatus()))).append(',')
                    .append(yuan(row.getGoodsAmountCent())).append(',')
                    .append(yuan(row.getShippingFeeCent())).append(',')
                    .append(yuan(discount)).append(',')
                    .append(yuan(row.getPayAmountCent())).append(',')
                    .append(yuan(row.getRefundedAmountCent())).append(',')
                    .append(csv("WECHAT".equals(row.getPaymentMode()) ? "微信支付" : "模拟支付")).append(',')
                    .append(csv(row.getLogisticsCompany())).append(',')
                    .append(csv(row.getLogisticsNo())).append('\n');
        }
        byte[] bytes = csv.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=orders.csv")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv;charset=UTF-8")).body(bytes);
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<OrderDtos.OrderView> complete(@PathVariable Long id) {
        assertScope(id);
        return ApiResponse.ok(toView(service.complete(TenantContext.require().tenantId(), id)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("order.manage")
    public ApiResponse<OrderDtos.OrderView> cancel(@PathVariable Long id,
                                                   @RequestBody(required = false) Map<String, String> body) {
        String reason = body == null ? "" : body.getOrDefault("reason", "");
        assertScope(id);
        for (PaymentReconcilePort port : reconcilePorts) {
            try {
                port.reconcilePending(TenantContext.require().tenantId(), id);
            } catch (Exception ex) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_CHECK_FAILED",
                        "暂时无法确认支付状态，请稍后再取消，避免误取消已付款订单");
            }
        }
        return ApiResponse.ok(toView(service.cancel(TenantContext.require().tenantId(), id, reason)));
    }

    @PostMapping("/{id}/refund")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("order.manage")
    public ApiResponse<OrderDtos.RefundView> refund(@PathVariable Long id,
                                                    @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                                    @RequestBody(required = false) OrderDtos.RefundRequest request) {
        Long amount = request == null ? null : request.amountCent();
        String reason = request == null ? null : request.reason();
        Boolean restoreStock = request != null ? request.restoreStock() : null;
        assertScope(id);
        OrderRefund refund = service.refund(TenantContext.require().tenantId(), id, amount, reason, idempotencyKey, restoreStock);
        return ApiResponse.ok(toRefundView(refund));
    }

    @PostMapping("/{id}/refunds/{refundId}/retry")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("order.manage")
    public ApiResponse<OrderDtos.RefundView> retryRefund(@PathVariable Long id, @PathVariable Long refundId) {
        assertScope(id);
        OrderRefund refund = service.retryFailedRefund(TenantContext.require().tenantId(), id, refundId);
        return ApiResponse.ok(toRefundView(refund));
    }

    private OrderDtos.RefundView toRefundView(OrderRefund refund) {
        return new OrderDtos.RefundView(refund.getId(), refund.getRefundNo(), refund.getAmountCent(),
                refund.getReason(), refund.getStatus(), refund.getCreatedAt(), refund.getErrorMessage());
    }

    private OrderDtos.OrderView toView(Order order) {
        String memberName = members.findByIdAndTenantId(order.getMemberId(), TenantContext.require().tenantId())
                .map(Member::getNickname).orElse("未知会员");
        return toView(order, memberName);
    }

    private String memberName(Long memberId, Long tenantId) {
        return members.findByIdAndTenantId(memberId, tenantId).map(Member::getNickname).orElse("未知会员");
    }

    private OrderDtos.OrderView toView(Order order, String memberName) {
        List<OrderDtos.ItemView> lines = orderItems.findByOrderId(order.getId()).stream().map(this::toItemView).toList();
        List<OrderDtos.RefundView> refundRows = service.refundsForOrder(order.getTenantId(), order.getId())
                .stream().map(this::toRefundView).toList();
        return toView(order, memberName, lines, refundRows);
    }

    private List<OrderDtos.OrderView> toViews(List<Order> rows) {
        return toViews(rows, true);
    }

    private List<OrderDtos.OrderView> toViews(List<Order> rows, boolean includeItems) {
        if (rows.isEmpty()) return List.of();
        Long tenantId = TenantContext.require().tenantId();
        Map<Long, String> memberNames = memberNames(rows, tenantId);
        Map<Long, List<OrderDtos.ItemView>> itemMap = includeItems ? toItemViews(rows) : Map.of();
        Map<Long, String> refundSummary = refundSummaries(rows, tenantId);
        return rows.stream().map(order -> {
            List<OrderDtos.ItemView> lines = itemMap.getOrDefault(order.getId(), List.of());
            return new OrderDtos.OrderView(order.getId(), order.getOrderNo(), order.getStatus(), order.getPaymentMode(),
                    order.getGoodsAmountCent(), order.getShippingFeeCent(), order.getPayAmountCent(),
                    order.getRefundedAmountCent(), order.getRefundProcessingAmountCent(),
                    memberNames.getOrDefault(order.getMemberId(), "未知会员"),
                    order.getLogisticsCompany(), order.getLogisticsNo(),
                    order.getCreatedAt(), order.getDeliveredAt(), order.getCompletedAt(),
                    order.getCouponAmountCent(), order.getMarketingDiscountCent(), order.getMemberDiscountCent(),
                    order.getMemberLevelName(), order.getDeliveryType(), order.getPickupPointId(),
                    order.getPickupPointName(), order.getPickupAddress(), order.getReceiverName(),
                    order.getReceiverPhone(), order.getDeliveryAddress(), order.getPickupCode(),
                    order.getRemark(), order.getPickupVerifiedAt() == null ? null : order.getPickupVerifiedAt().toString(),
                    refundSummary.get(order.getId()), lines);
        }).toList();
    }

    private OrderDtos.OrderView toView(Order order, String memberName, List<OrderDtos.ItemView> lines,
                                       List<OrderDtos.RefundView> refundRows) {
        boolean failedRefund = refundRows.stream().anyMatch(r -> "FAILED".equals(r.status()));
        boolean processingRefund = refundRows.stream().anyMatch(r -> Set.of("REQUESTED", "SUBMITTING", "PROCESSING").contains(r.status()));
        String summary = failedRefund ? "退款失败" : processingRefund ? "退款中" : order.getStatus();
        return new OrderDtos.OrderView(order.getId(), order.getOrderNo(), order.getStatus(), order.getPaymentMode(),
                order.getGoodsAmountCent(), order.getShippingFeeCent(), order.getPayAmountCent(),
                order.getRefundedAmountCent(), order.getRefundProcessingAmountCent(), memberName,
                order.getLogisticsCompany(), order.getLogisticsNo(), order.getCreatedAt(), order.getDeliveredAt(),
                order.getCompletedAt(), order.getCouponAmountCent(), order.getMarketingDiscountCent(),
                order.getMemberDiscountCent(), order.getMemberLevelName(), order.getDeliveryType(), order.getPickupPointId(),
                order.getPickupPointName(), order.getPickupAddress(), order.getReceiverName(),
                order.getReceiverPhone(), order.getDeliveryAddress(), order.getPickupCode(),
                order.getRemark(), order.getPickupVerifiedAt() == null ? null : order.getPickupVerifiedAt().toString(),
                summary, lines);
    }

    private Map<Long, String> refundSummaries(List<Order> rows, Long tenantId) {
        Map<Long, String> result = new java.util.HashMap<>();
        for (Order order : rows) {
            List<OrderRefund> list = service.refundsForOrder(tenantId, order.getId());
            if (list.stream().anyMatch(r -> "FAILED".equals(r.getStatus()))) result.put(order.getId(), "退款失败");
            else if (list.stream().anyMatch(r -> Set.of("REQUESTED", "SUBMITTING", "PROCESSING").contains(r.getStatus()))) {
                result.put(order.getId(), "退款中");
            }
        }
        return result;
    }

    private OrderDtos.ItemView toItemView(OrderItem item) {
        return new OrderDtos.ItemView(item.getId(), item.getProductId(), item.getProductName(),
                item.getSkuId(), item.getSkuName(), item.getUnitPriceCent(), item.getQuantity(), item.getSubtotalCent());
    }

    private Map<Long, List<OrderDtos.ItemView>> toItemViews(List<Order> rows) {
        if (rows.isEmpty()) return Map.of();
        Set<Long> ids = rows.stream().map(Order::getId).collect(Collectors.toSet());
        return orderItems.findByOrderIdIn(ids).stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderId,
                        Collectors.mapping(this::toItemView, Collectors.toList())));
    }

    private Map<Long, String> memberNames(List<Order> rows, Long tenantId) {
        if (rows.isEmpty()) return Map.of();
        return members.findByIdInAndTenantId(
                        rows.stream().map(Order::getMemberId).collect(Collectors.toSet()), tenantId).stream()
                .filter(member -> member.getNickname() != null)
                .collect(Collectors.toMap(Member::getId, Member::getNickname));
    }

    private long nz(Long value) {
        return value == null ? 0L : value;
    }

    private String yuan(Long cents) {
        return String.format(java.util.Locale.ROOT, "%.2f", nz(cents) / 100.0);
    }

    private String csv(String value) {
        if (value == null) return "";
        String safe = value;
        if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private void assertScope(Long orderId) {
        TenantContext.Context context = TenantContext.require();
        Long storeId = permissions.currentStoreId(context.tenantId(), context.userId(), context.role());
        if (storeId == null) return;
        Order order = orders.findByIdAndTenantId(orderId, context.tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (!storeId.equals(order.getStoreId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "STORE_SCOPE", "无权操作其他门店订单");
        }
    }
}

