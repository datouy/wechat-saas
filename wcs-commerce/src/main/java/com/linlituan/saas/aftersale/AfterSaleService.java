package com.linlituan.saas.aftersale;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.security.TenantContext;
import org.springframework.core.env.Environment;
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
    private final long slaHours;

    public AfterSaleService(AfterSaleRepository afterSales, OrderRepository orders,
                            OrderService orderService, AuditService audit, Environment environment) {
        this.afterSales = afterSales;
        this.orders = orders;
        this.orderService = orderService;
        this.audit = audit;
        this.slaHours = Math.max(1, environment.getProperty("app.after-sale.sla-hours", Long.class, 48L));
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
        String type = normalizeType(request.type());
        if (afterSales.existsByTenantIdAndOrderIdAndStatusIn(tenantId, order.getId(),
                List.of("PENDING", "APPROVED", "WAIT_RETURN", "RETURNING", "WAIT_EXCHANGE"))) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_EXISTS", "该订单已有处理中或已通过的售后");
        }
        long desired = 0L;
        if ("REFUND".equals(type) || "RETURN_REFUND".equals(type)) {
            long refunded = order.getRefundedAmountCent() == null ? 0 : order.getRefundedAmountCent();
            long processing = order.getRefundProcessingAmountCent() == null ? 0 : order.getRefundProcessingAmountCent();
            long refundable = order.getPayAmountCent() - refunded - processing;
            if (refundable <= 0) throw new ApiException(HttpStatus.CONFLICT, "REFUND_EXHAUSTED", "订单已无退款额度");
            desired = request.desiredAmountCent() == null ? refundable : request.desiredAmountCent();
            if (desired <= 0 || desired > refundable) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "AFTER_SALE_AMOUNT", "售后金额无效");
            }
        }
        AfterSale item = new AfterSale();
        item.setTenantId(tenantId);
        item.setOrderId(order.getId());
        item.setMemberId(memberId);
        item.setType(type);
        item.setReason(trim(request.reason(), 300));
        item.setDesiredAmountCent(desired);
        item.setStatus("PENDING");
        item.setSlaDeadline(Instant.now().plus(slaHours, java.time.temporal.ChronoUnit.HOURS));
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

    public AfterSaleDtos.View handle(Long tenantId, Long id, AfterSaleDtos.HandleRequest request) {
        Long orderId = prepareHandle(tenantId, id, request);
        if (orderId != null) {
            AfterSale item = afterSales.findByIdAndTenantId(id, tenantId).orElseThrow();
            orderService.refund(tenantId, orderId, item.getDesiredAmountCent(), item.getReason(),
                    "aftersale-" + item.getId());
        }
        return view(tenantId, id);
    }

    @Transactional
    public Long prepareHandle(Long tenantId, Long id, AfterSaleDtos.HandleRequest request) {
        if (request == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "处理结果不能为空");
        AfterSale item = afterSales.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        if (!"PENDING".equals(item.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE", "当前售后已处理");
        }
        if (request.approved()) {
            if ("RETURN_REFUND".equals(item.getType()) || "EXCHANGE".equals(item.getType())) {
                item.setStatus("WAIT_RETURN");
            } else if ("COMPLAINT".equals(item.getType())) {
                item.setStatus("APPROVED");
            } else {
                item.setStatus("APPROVED");
            }
        } else {
            item.setStatus("REJECTED");
        }
        item.setHandleNote(trim(request.note(), 500));
        item.setHandledBy(TenantContext.require().userId());
        item.setHandledAt(Instant.now());
        afterSales.save(item);
        audit.record("after-sale.handle", "after-sale", String.valueOf(id),
                Map.of("status", item.getStatus()));
        return "REFUND".equals(item.getType()) && request.approved() ? item.getOrderId() : null;
    }

    @Transactional
    public AfterSaleDtos.View submitReturn(Long tenantId, Long memberId, Long id,
                                           AfterSaleDtos.ReturnShipmentRequest request) {
        AfterSale item = afterSales.findByIdAndTenantIdAndMemberId(id, tenantId, memberId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        if (!"WAIT_RETURN".equals(item.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE", "当前状态不能填写退货物流");
        }
        item.setReturnCompany(request.company().trim());
        item.setReturnTrackingNo(request.trackingNo().trim());
        item.setReturnedAt(Instant.now());
        item.setStatus("RETURNING");
        return AfterSaleDtos.View.from(afterSales.save(item));
    }

    public AfterSaleDtos.View receiveReturn(Long tenantId, Long id, String note) {
        Long orderId = prepareReceiveReturn(tenantId, id, note);
        if (orderId != null) {
            AfterSale item = afterSales.findByIdAndTenantId(id, tenantId).orElseThrow();
            orderService.refund(tenantId, orderId, item.getDesiredAmountCent(), item.getReason(),
                    "aftersale-return-" + item.getId());
        }
        return view(tenantId, id);
    }

    @Transactional
    public Long prepareReceiveReturn(Long tenantId, Long id, String note) {
        AfterSale item = afterSales.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        if (!"RETURNING".equals(item.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE", "当前状态不能确认收货");
        }
        item.setReceivedAt(Instant.now());
        item.setReceivedBy(TenantContext.require().userId());
        item.setHandleNote(trim(note, 500));
        if ("EXCHANGE".equals(item.getType())) {
            item.setStatus("WAIT_EXCHANGE");
        } else {
            item.setStatus("RECEIVED");
        }
        afterSales.save(item);
        return "RETURN_REFUND".equals(item.getType()) ? item.getOrderId() : null;
    }

    private AfterSaleDtos.View view(Long tenantId, Long id) {
        return AfterSaleDtos.View.from(afterSales.findByIdAndTenantId(id, tenantId).orElseThrow());
    }

    @Transactional
    public AfterSaleDtos.View shipExchange(Long tenantId, Long id, AfterSaleDtos.ShipExchangeRequest request) {
        AfterSale item = afterSales.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        if (!"EXCHANGE".equals(item.getType()) || !"WAIT_EXCHANGE".equals(item.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE", "当前售后不能寄出换货商品");
        }
        item.setExchangeCompany(request.company().trim());
        item.setExchangeTrackingNo(request.trackingNo().trim());
        item.setExchangeShippedAt(Instant.now());
        item.setStatus("EXCHANGED");
        item.setExchangedAt(Instant.now());
        audit.record("after-sale.exchange-ship", "after-sale", String.valueOf(id),
                Map.of("company", item.getExchangeCompany(), "trackingNo", item.getExchangeTrackingNo()));
        return AfterSaleDtos.View.from(afterSales.save(item));
    }

    private String normalizeType(String value) {
        String type = value == null || value.isBlank() ? "REFUND" : value.toUpperCase();
        if (!java.util.Set.of("REFUND", "RETURN_REFUND", "EXCHANGE", "COMPLAINT").contains(type)) {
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
