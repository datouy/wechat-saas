package com.linlituan.saas.order;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.PageResponse;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.security.PermissionService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/admin/orders")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
@com.linlituan.saas.common.RequirePermission({"order.manage", "order.fulfill"})
public class OrderController {
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final OrderRefundRepository refunds;
    private final MemberRepository members;
    private final OrderService service;
    private final PermissionService permissions;

    public OrderController(OrderRepository orders, OrderItemRepository orderItems, OrderRefundRepository refunds,
                           MemberRepository members, OrderService service, PermissionService permissions) {
        this.orders = orders;
        this.orderItems = orderItems;
        this.refunds = refunds;
        this.members = members;
        this.service = service;
        this.permissions = permissions;
    }

    @GetMapping
    public ApiResponse<PageResponse<OrderDtos.OrderView>> list(@RequestParam(required = false) String status,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        Long tenantId = TenantContext.require().tenantId();
        PageRequest pageable = PageRequest.of(Math.max(0, page - 1), Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        TenantContext.Context context = TenantContext.require();
        Long storeId = permissions.currentStoreId(tenantId, context.userId(), context.role());
        Page<Order> result;
        if (storeId == null) {
            result = status == null || status.isBlank()
                    ? orders.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable)
                    : orders.findByTenantIdAndStatusOrderByCreatedAtDesc(
                            tenantId, status.trim().toUpperCase(), pageable);
        } else {
            result = status == null || status.isBlank()
                    ? orders.findByTenantIdAndStoreIdOrderByCreatedAtDesc(tenantId, storeId, pageable)
                    : orders.findByTenantIdAndStoreIdAndStatusOrderByCreatedAtDesc(
                            tenantId, storeId, status.trim().toUpperCase(), pageable);
        }
        List<OrderDtos.OrderView> views = toViews(result.getContent());
        return ApiResponse.ok(PageResponse.of(views, result.getTotalElements(), result.getTotalPages(),
                result.getNumber(), result.getSize()));
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderDtos.OrderDetail> detail(@PathVariable Long id) {
        Long tenantId = TenantContext.require().tenantId();
        assertScope(id);
        Order order = orders.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        List<OrderDtos.ItemView> items = orderItems.findByOrderId(order.getId()).stream()
                .map(item -> new OrderDtos.ItemView(item.getId(), item.getProductId(), item.getProductName(),
                        item.getSkuId(), item.getSkuName(), item.getUnitPriceCent(),
                        item.getQuantity(), item.getSubtotalCent()))
                .toList();
        List<OrderDtos.RefundView> refundRows = refunds.findByTenantIdAndOrderIdOrderByCreatedAtDesc(tenantId, id).stream()
                .map(item -> new OrderDtos.RefundView(item.getId(), item.getRefundNo(), item.getAmountCent(),
                        item.getReason(), item.getStatus(), item.getCreatedAt()))
                .toList();
        return ApiResponse.ok(new OrderDtos.OrderDetail(toView(order), items, refundRows));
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
                    "真实支付订单必须通过微信支付结果确认");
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
            @RequestBody List<OrderDtos.BulkDeliverItem> rows) {
        if (rows != null) rows.stream().map(OrderDtos.BulkDeliverItem::orderId)
                .filter(java.util.Objects::nonNull).forEach(this::assertScope);
        return ApiResponse.ok(toViews(service.bulkDeliver(TenantContext.require().tenantId(), rows)));
    }

    @PostMapping("/{id}/pickup-verify")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<OrderDtos.OrderView> pickupVerify(@PathVariable Long id,
                                                         @RequestBody java.util.Map<String, String> body) {
        String code = body == null ? "" : body.getOrDefault("code", "");
        assertScope(id);
        return ApiResponse.ok(toView(service.verifyPickup(TenantContext.require().tenantId(), id, code)));
    }

    @PostMapping("/pickup-verify-code")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<OrderDtos.OrderView> pickupVerifyByCode(@RequestBody java.util.Map<String, String> body) {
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
    public ResponseEntity<byte[]> exportCsv(@RequestParam(required = false) String status) {
        Long tenantId = TenantContext.require().tenantId();
        TenantContext.Context context = TenantContext.require();
        Long storeId = permissions.currentStoreId(tenantId, context.userId(), context.role());
        PageRequest exportPage = PageRequest.of(0, 10000, Sort.by("createdAt").descending());
        Page<Order> exportResult;
        if (storeId == null) {
            exportResult = status == null || status.isBlank()
                    ? orders.findByTenantIdOrderByCreatedAtDesc(tenantId, exportPage)
                    : orders.findByTenantIdAndStatusOrderByCreatedAtDesc(
                            tenantId, status.toUpperCase(), exportPage);
        } else {
            exportResult = status == null || status.isBlank()
                    ? orders.findByTenantIdAndStoreIdOrderByCreatedAtDesc(tenantId, storeId, exportPage)
                    : orders.findByTenantIdAndStoreIdAndStatusOrderByCreatedAtDesc(
                            tenantId, storeId, status.toUpperCase(), exportPage);
        }
        List<Order> rows = exportResult.getContent();
        Map<Long, String> memberNames = memberNames(rows, tenantId);
        StringBuilder csv = new StringBuilder("\uFEFF订单号,客户,状态,商品金额,运费,实付,已退,支付方式,物流公司,物流单号,创建时间\n");
        for (Order row : rows) {
            String memberName = memberNames.getOrDefault(row.getMemberId(), "");
            csv.append(csv(row.getOrderNo())).append(',').append(csv(memberName)).append(',')
                    .append(csv(row.getStatus())).append(',').append(row.getGoodsAmountCent()).append(',')
                    .append(row.getShippingFeeCent()).append(',').append(row.getPayAmountCent()).append(',')
                    .append(row.getRefundedAmountCent()).append(',').append(csv(row.getPaymentMode())).append(',')
                    .append(csv(row.getLogisticsCompany())).append(',').append(csv(row.getLogisticsNo())).append(',')
                    .append(csv(row.getCreatedAt() == null ? "" : row.getCreatedAt().toString())).append('\n');
        }
        byte[] bytes = csv.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=orders.csv")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(bytes);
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
                                                   @RequestBody(required = false) java.util.Map<String, String> body) {
        String reason = body == null ? "" : body.getOrDefault("reason", "");
        assertScope(id);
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
        assertScope(id);
        OrderRefund refund = service.refund(TenantContext.require().tenantId(), id, amount, reason, idempotencyKey);
        return ApiResponse.ok(new OrderDtos.RefundView(refund.getId(), refund.getRefundNo(), refund.getAmountCent(),
                refund.getReason(), refund.getStatus(), refund.getCreatedAt()));
    }

    private OrderDtos.OrderView toView(Order order) {
        String memberName = members.findById(order.getMemberId()).map(Member::getNickname).orElse("未知会员");
        return toView(order, memberName);
    }

    private List<OrderDtos.OrderView> toViews(List<Order> rows) {
        if (rows.isEmpty()) return List.of();
        Map<Long, String> memberNames = memberNames(rows, TenantContext.require().tenantId());
        return rows.stream().map(order -> toView(order,
                memberNames.getOrDefault(order.getMemberId(), "未知会员"))).toList();
    }

    private Map<Long, String> memberNames(List<Order> rows, Long tenantId) {
        if (rows.isEmpty()) return Map.of();
        return members.findByIdInAndTenantId(
                        rows.stream().map(Order::getMemberId).collect(Collectors.toSet()), tenantId).stream()
                .filter(member -> member.getNickname() != null)
                .collect(Collectors.toMap(Member::getId, Member::getNickname));
    }

    private OrderDtos.OrderView toView(Order order, String memberName) {
        return new OrderDtos.OrderView(order.getId(), order.getOrderNo(), order.getStatus(),
                order.getPaymentMode(), order.getGoodsAmountCent(), order.getShippingFeeCent(),
                order.getPayAmountCent(),
                order.getRefundedAmountCent(), order.getRefundProcessingAmountCent(), memberName,
                order.getLogisticsCompany(), order.getLogisticsNo(),
                order.getCreatedAt(), order.getDeliveredAt(), order.getCompletedAt(),
                order.getCouponAmountCent(), order.getMarketingDiscountCent(), order.getMemberDiscountCent(),
                order.getMemberLevelName(), order.getDeliveryType(), order.getPickupPointId(),
                order.getPickupPointName(), order.getPickupAddress(), order.getReceiverName(),
                order.getReceiverPhone(), order.getDeliveryAddress(), order.getPickupCode());
    }

    private String csv(String value) {
        if (value == null) return "";
        String safe = value;
        if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) {
            safe = "'" + safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private void assertScope(Long orderId) {
        TenantContext.Context context = TenantContext.require();
        Long storeId = permissions.currentStoreId(context.tenantId(), context.userId(), context.role());
        if (storeId == null) return;
        Order order = orders.findByIdAndTenantId(orderId, context.tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (order.getStoreId() != null && !storeId.equals(order.getStoreId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "STORE_SCOPE", "无权操作其他门店订单");
        }
    }
}

