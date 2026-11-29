package com.linlituan.saas.aftersale;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class AfterSaleService {
    private final AfterSaleRepository afterSales;
    private final OrderRepository orders;
    private final OrderService orderService;
    private final AuditService audit;

    public AfterSaleService(AfterSaleRepository afterSales, OrderRepository orders,
                            OrderService orderService, AuditService audit) {
        this.afterSales = afterSales;
        this.orders = orders;
        this.orderService = orderService;
        this.audit = audit;
    }

    public List<AfterSaleDtos.View> mine(Long tenantId, Long memberId) {
        return afterSales.findByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId).stream()
                .map(AfterSaleDtos.View::from).toList();
    }

    @Transactional
    public AfterSaleDtos.View create(Long tenantId, Long memberId, AfterSaleDtos.CreateRequest request) {
        if (request == null || request.orderId() == null || blank(request.reason())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "订单和售后原因不能为空");
        }
        Order order = orders.findByIdAndTenantId(request.orderId(), tenantId)
                .filter(item -> item.getMemberId().equals(memberId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (!java.util.Set.of("PAID", "DELIVERING", "COMPLETED").contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "当前订单状态不支持售后");
        }
        if (afterSales.existsByTenantIdAndOrderIdAndStatusIn(tenantId, order.getId(),
                List.of("PENDING", "APPROVED"))) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_EXISTS", "该订单已有处理中或已通过的售后");
        }
        long refundable = order.getPayAmountCent() - (order.getRefundedAmountCent() == null ? 0 : order.getRefundedAmountCent());
        if (refundable <= 0) throw new ApiException(HttpStatus.CONFLICT, "REFUND_EXHAUSTED", "订单已无退款额度");
        long desired = request.desiredAmountCent() == null ? refundable : request.desiredAmountCent();
        if (desired <= 0 || desired > refundable) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AFTER_SALE_AMOUNT", "售后金额无效");
        }
        AfterSale item = new AfterSale();
        item.setTenantId(tenantId);
        item.setOrderId(order.getId());
        item.setMemberId(memberId);
        item.setType(normalizeType(request.type()));
        item.setReason(trim(request.reason(), 300));
        item.setDesiredAmountCent(desired);
        item.setStatus("PENDING");
        afterSales.save(item);
        audit.record("after-sale.create", "after-sale", String.valueOf(item.getId()),
                Map.of("orderNo", order.getOrderNo(), "amountCent", desired));
        return AfterSaleDtos.View.from(item);
    }

    @Transactional
    public AfterSaleDtos.View cancel(Long tenantId, Long memberId, Long id) {
        AfterSale item = afterSales.findByIdAndTenantIdAndMemberId(id, tenantId, memberId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        if (!"PENDING".equals(item.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE", "当前售后状态不可取消");
        }
        item.setStatus("CANCELLED");
        afterSales.save(item);
        return AfterSaleDtos.View.from(item);
    }

    public List<AfterSaleDtos.View> list(Long tenantId) {
        return afterSales.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(AfterSaleDtos.View::from).toList();
    }

    @Transactional
    public AfterSaleDtos.View handle(Long tenantId, Long id, AfterSaleDtos.HandleRequest request) {
        if (request == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "处理结果不能为空");
        AfterSale item = afterSales.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        if (!"PENDING".equals(item.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE", "当前售后已处理");
        }
        if (request.approved()) {
            orderService.refund(tenantId, item.getOrderId(), item.getDesiredAmountCent(), item.getReason(),
                    "aftersale-" + item.getId());
            item.setStatus("APPROVED");
        } else {
            item.setStatus("REJECTED");
        }
        item.setHandleNote(trim(request.note(), 500));
        item.setHandledBy(TenantContext.require().userId());
        item.setHandledAt(Instant.now());
        afterSales.save(item);
        audit.record("after-sale.handle", "after-sale", String.valueOf(id),
                Map.of("status", item.getStatus()));
        return AfterSaleDtos.View.from(item);
    }

    private String normalizeType(String value) {
        String type = value == null || value.isBlank() ? "REFUND" : value.toUpperCase();
        if (!java.util.Set.of("REFUND", "RETURN_REFUND", "COMPLAINT").contains(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AFTER_SALE_TYPE", "售后类型无效");
        }
        return type;
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private String trim(String value, int max) {
        if (value == null) return "";
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }
}
