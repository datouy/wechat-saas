package com.linlituan.saas.aftersale;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.content.AssetService;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderItem;
import com.linlituan.saas.order.OrderItemRepository;
import com.linlituan.saas.order.OrderRefund;
import com.linlituan.saas.order.OrderRefundRepository;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.security.TenantContext;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AfterSaleService {
    private static final List<String> ACTIVE_STATUSES = List.of(
            "PENDING", "APPROVED", "REFUNDING", "WAIT_RETURN", "RETURNING", "WAIT_EXCHANGE");
    private final AfterSaleRepository afterSales;
    private final OrderRepository orders;
    private final OrderService orderService;
    private final OrderItemRepository orderItems;
    private final AssetService assets;
    private final AuditService audit;
    private final MemberRepository members;
    private final OrderRefundRepository refunds;
    private final TransactionTemplate shortTx;
    private final TransactionTemplate nonTx;
    private final long slaHours;

    public AfterSaleService(AfterSaleRepository afterSales, OrderRepository orders,
                            OrderService orderService, OrderItemRepository orderItems, AssetService assets,
                            AuditService audit, MemberRepository members, Environment environment,
                            OrderRefundRepository refunds, PlatformTransactionManager transactionManager) {
        this.afterSales = afterSales;
        this.orders = orders;
        this.orderService = orderService;
        this.orderItems = orderItems;
        this.assets = assets;
        this.audit = audit;
        this.members = members;
        this.refunds = refunds;
        this.shortTx = new TransactionTemplate(transactionManager);
        this.shortTx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.nonTx = new TransactionTemplate(transactionManager);
        this.nonTx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
        this.slaHours = Math.max(1, environment.getProperty("app.after-sale.sla-hours", Long.class, 48L));
    }

    public List<AfterSaleDtos.View> mine(Long tenantId, Long memberId) {
        List<AfterSale> rows = afterSales.findByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId);
        hydrateRefundErrors(tenantId, rows);
        Map<Long, String> orderNos = orderNos(tenantId, rows);
        return rows.stream().map(item -> AfterSaleDtos.View.from(item, null, orderNos.get(item.getOrderId())))
                .toList();
    }

    @Transactional
    public AfterSaleDtos.View create(Long tenantId, Long memberId, AfterSaleDtos.CreateRequest request) {
        if (request == null || request.orderId() == null || blank(request.reason())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "订单和售后原因不能为空");
        }
        // The order row is the serialization point for all after-sales on this order. Without it,
        // two concurrent requests can both pass the active-exists check and create duplicate cases.
        Order order = orders.findByIdAndTenantIdForUpdate(request.orderId(), tenantId)
                .filter(item -> item.getMemberId().equals(memberId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (!java.util.Set.of("PAID", "DELIVERING", "COMPLETED").contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "当前订单状态不支持售后");
        }
        OrderItem selectedItem = null;
        if (request.orderItemId() != null) {
            selectedItem = orderItems.findByIdAndOrderId(request.orderItemId(), order.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ORDER_ITEM", "售后商品不属于当前订单"));
        }
        String type = normalizeType(request.type());
        boolean activeExists = afterSales.findByTenantIdAndOrderIdAndStatusIn(
                        tenantId, order.getId(), ACTIVE_STATUSES).stream()
                .anyMatch(active -> request.orderItemId() == null
                        || active.getOrderItemId() == null
                        || request.orderItemId().equals(active.getOrderItemId()));
        if (activeExists) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_EXISTS",
                    request.orderItemId() == null ? "该订单已有处理中的售后，请等待处理完成" : "该商品已有处理中的售后");
        }
        long desired = 0L;
        boolean restoreStock = false;
        if ("REFUND".equals(type) || "RETURN_REFUND".equals(type)) {
            long refunded = order.getRefundedAmountCent() == null ? 0 : order.getRefundedAmountCent();
            long processing = order.getRefundProcessingAmountCent() == null ? 0 : order.getRefundProcessingAmountCent();
            long refundable = order.getPayAmountCent() - refunded - processing;
            if (refundable <= 0) throw new ApiException(HttpStatus.CONFLICT, "REFUND_EXHAUSTED", "订单已无退款额度");
            desired = request.desiredAmountCent() == null ? refundable : request.desiredAmountCent();
            if (request.desiredAmountCent() == null && selectedItem != null) {
                desired = Math.min(refundable, selectedItem.getSubtotalCent());
            }
            if (desired <= 0 || desired > refundable) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "AFTER_SALE_AMOUNT", "售后金额无效");
            }
            // Stock restoration after a return is a merchant decision made when goods are received.
            // A member cannot turn a refund-only request into a restocking request through the API.
            restoreStock = "RETURN_REFUND".equals(type);
        }
        AfterSale item = new AfterSale();
        item.setTenantId(tenantId);
        item.setOrderId(order.getId());
        item.setMemberId(memberId);
        item.setOrderItemId(request.orderItemId());
        item.setType(type);
        item.setReason(trim(request.reason(), 300));
        item.setEvidenceJson(assets.validatePrivateMemberAssets(tenantId, memberId, request.evidenceAssetIds())
                .stream().map(String::valueOf).collect(Collectors.joining(",")));
        item.setDesiredAmountCent(desired);
        item.setRestoreStock(restoreStock);
        item.setStatus("PENDING");
        item.setSlaDeadline(Instant.now().plus(slaHours, java.time.temporal.ChronoUnit.HOURS));
        afterSales.save(item);
        audit.record("after-sale.create", "after-sale", String.valueOf(item.getId()),
                Map.of("orderNo", order.getOrderNo(), "amountCent", desired));
        return AfterSaleDtos.View.from(item);
    }

    @Transactional
    public AfterSaleDtos.View cancel(Long tenantId, Long memberId, Long id) {
        AfterSale item = afterSales.findByIdAndTenantIdAndMemberIdForUpdate(id, tenantId, memberId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        if (!"PENDING".equals(item.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE", "当前售后状态不可取消");
        }
        item.setStatus("CANCELLED");
        afterSales.save(item);
        return AfterSaleDtos.View.from(item);
    }

    public List<AfterSaleDtos.View> list(Long tenantId) {
        return list(tenantId, 0, 100);
    }

    public List<AfterSaleDtos.View> list(Long tenantId, int page, int size) {
        return list(tenantId, null, page, size);
    }

    public List<AfterSaleDtos.View> list(Long tenantId, Long storeId, int page, int size) {
        List<AfterSale> rows = afterSales.findForScope(tenantId, storeId,
                        org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size))))
                .getContent();
        hydrateRefundErrors(tenantId, rows);
        if (rows.isEmpty()) return List.of();
        Map<Long, Order> orderById = orders.findByIdInAndTenantId(
                        rows.stream().map(AfterSale::getOrderId).collect(Collectors.toSet()), tenantId).stream()
                .collect(Collectors.toMap(Order::getId, Function.identity()));
        Map<Long, String> memberNames = members.findByIdInAndTenantId(
                        rows.stream().map(AfterSale::getMemberId).collect(Collectors.toSet()), tenantId).stream()
                .collect(Collectors.toMap(Member::getId, member ->
                        member.getNickname() == null || member.getNickname().isBlank()
                                ? "未命名会员" : member.getNickname()));
        return rows.stream().map(item -> AfterSaleDtos.View.from(item,
                memberNames.getOrDefault(item.getMemberId(), "未命名会员"),
                orderById.containsKey(item.getOrderId()) ? orderById.get(item.getOrderId()).getOrderNo() : null))
                .toList();
    }

    public void assertStoreScope(Long tenantId, Long id, Long storeId) {
        if (storeId == null) return;
        AfterSale item = afterSales.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        Order order = orders.findByIdAndTenantId(item.getOrderId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (!storeId.equals(order.getStoreId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "STORE_SCOPE", "无权操作其他门店售后");
        }
    }

    /**
     * Business state transition commits BEFORE any external refund call, so a refund failure
     * never rolls back approval half-way or leaves a stale MySQL snapshot behind.
     */
    public AfterSaleDtos.View handle(Long tenantId, Long id, AfterSaleDtos.HandleRequest request) {
        // Suspend any ambient transaction opened by TenantServiceBoundaryAspect so state changes
        // commit before we touch payment channels or touch the same after-sale row from a child tx.
        return nonTx.execute(s -> {
            Long orderId = shortTx.execute(tx -> markHandleInTx(tenantId, id, request));
            if (orderId != null) {
                AfterSale item = afterSales.findByIdAndTenantId(id, tenantId).orElseThrow();
                OrderRefund refund = orderService.refund(tenantId, orderId, item.getDesiredAmountCent(),
                        item.getReason(), "aftersale-" + item.getId(), item.getRestoreStock());
                linkRefund(tenantId, id, refund);
            }
            return view(tenantId, id);
        });
    }

    public Long markHandle(Long tenantId, Long id, AfterSaleDtos.HandleRequest request) {
        return shortTx.execute(tx -> markHandleInTx(tenantId, id, request));
    }

    private Long markHandleInTx(Long tenantId, Long id, AfterSaleDtos.HandleRequest request) {
        if (request == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "处理结果不能为空");
        AfterSale item = afterSales.findByIdAndTenantIdForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        boolean refundType = isRefundType(item.getType());
        if (!"PENDING".equals(item.getStatus())) {
            // Legacy recovery: an approval whose refund was never created.
            if (request.approved() && refundType && "APPROVED".equals(item.getStatus()) && item.getRefundNo() == null) {
                item.setStatus("REFUNDING");
                item.setRestoreStock(Boolean.TRUE.equals(request.restoreStock()));
                afterSales.save(item);
                return item.getOrderId();
            }
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE", "当前售后已处理");
        }
        if (request.approved()) {
            if ("RETURN_REFUND".equals(item.getType()) || "EXCHANGE".equals(item.getType())) {
                item.setStatus("WAIT_RETURN");
            } else if (refundType) {
                item.setStatus("REFUNDING");
                if (request.restoreStock() != null) item.setRestoreStock(request.restoreStock());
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
                Map.of("status", item.getStatus(), "approved", request.approved()));
        // RETURN_REFUND is only approved for return at this point. It must wait for the member
        // to ship the goods and the merchant to confirm receipt before any money is refunded.
        return refundType && request.approved() && "REFUNDING".equals(item.getStatus())
                ? item.getOrderId() : null;
    }

    public AfterSaleDtos.View retryRefund(Long tenantId, Long id) {
        return nonTx.execute(s -> {
            AfterSale item = afterSales.findByIdAndTenantId(id, tenantId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
            if (!isRefundType(item.getType())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "AFTER_SALE_TYPE", "该售后不涉及退款");
            }
            boolean retryable = "REFUND_FAILED".equals(item.getStatus())
                    || "REFUNDING".equals(item.getStatus())
                    || "REFUND".equals(item.getType()) && "APPROVED".equals(item.getStatus());
            if (!retryable) {
                throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE",
                        "只有退款失败或已批准但尚未创建退款单的售后可以重试");
            }
            OrderRefund refund = null;
            if (item.getRefundNo() != null && !item.getRefundNo().isBlank()) {
                refund = refunds.findByTenantIdAndRefundNo(tenantId, item.getRefundNo()).orElse(null);
            }
            if (refund != null && "FAILED".equals(refund.getStatus())) {
                refund = orderService.retryFailedRefund(tenantId, item.getOrderId(), refund.getId());
            } else if (refund == null) {
                Order order = orders.findByIdAndTenantId(item.getOrderId(), tenantId).orElseThrow();
                long processing = order.getRefundProcessingAmountCent() == null ? 0 : order.getRefundProcessingAmountCent();
                long refunded = order.getRefundedAmountCent() == null ? 0 : order.getRefundedAmountCent();
                long amount = item.getDesiredAmountCent();
                if (refunded + processing + amount > order.getPayAmountCent()) {
                    amount = order.getPayAmountCent() - refunded - processing;
                }
                if (amount <= 0) throw new ApiException(HttpStatus.CONFLICT, "REFUND_EXHAUSTED", "订单剩余可退金额不足");
                // Reuse the original operation key. A crash can persist the refund without linking
                // its number back to the case; a timestamp key would create a second refund instead
                // of recovering that first row.
                String operationKey = "RETURN_REFUND".equals(item.getType())
                        ? "aftersale-return-" + id : "aftersale-" + id;
                refund = orderService.refund(tenantId, item.getOrderId(), amount, item.getReason(),
                        operationKey, item.getRestoreStock());
            }
            if (refund != null) linkRefund(tenantId, id, refund);
            return view(tenantId, id);
        });
    }

    public void linkRefund(Long tenantId, Long id, OrderRefund refund) {
        if (refund == null) return;
        shortTx.executeWithoutResult(s -> {
            AfterSale item = afterSales.findByIdAndTenantIdForUpdate(id, tenantId).orElse(null);
            if (item == null) return;
            applyRefundStatus(item, refund);
        });
    }

    public AfterSaleDtos.View receiveReturn(Long tenantId, Long id, String note, Boolean restoreStock) {
        return nonTx.execute(s -> {
            Long orderId = shortTx.execute(tx -> prepareReceiveReturnInTx(tenantId, id, note, restoreStock));
            if (orderId != null) {
                AfterSale item = afterSales.findByIdAndTenantId(id, tenantId).orElseThrow();
                OrderRefund refund = orderService.refund(tenantId, orderId, item.getDesiredAmountCent(), item.getReason(),
                        "aftersale-return-" + item.getId(), item.getRestoreStock());
                linkRefund(tenantId, id, refund);
            }
            return view(tenantId, id);
        });
    }

    public Long prepareReceiveReturn(Long tenantId, Long id, String note, Boolean restoreStock) {
        return shortTx.execute(tx -> prepareReceiveReturnInTx(tenantId, id, note, restoreStock));
    }

    private Long prepareReceiveReturnInTx(Long tenantId, Long id, String note, Boolean restoreStock) {
        AfterSale item = afterSales.findByIdAndTenantIdForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        if (!"RETURNING".equals(item.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE", "当前状态不能确认收货");
        }
        item.setReceivedAt(Instant.now());
        item.setReceivedBy(TenantContext.require().userId());
        if (note != null && !note.isBlank()) {
            item.setHandleNote(trim(note, 500));
        }
        boolean isReturnRefund = "RETURN_REFUND".equals(item.getType());
        if (isReturnRefund) {
            item.setRestoreStock(restoreStock == null || restoreStock);
            item.setStatus("REFUNDING");
        } else if ("EXCHANGE".equals(item.getType())) {
            item.setStatus("WAIT_EXCHANGE");
        } else {
            item.setStatus("RECEIVED");
        }
        afterSales.save(item);
        audit.record("after-sale.return-received", "after-sale", String.valueOf(id), Map.of("type", item.getType()));
        return isReturnRefund ? item.getOrderId() : null;
    }

    /** Synchronizes after-sale rows when any refund (from order page or after-sale) reaches a final state. */
    public void onRefundStatusChanged(Long tenantId, OrderRefund refund, boolean success) {
        if (refund == null) return;
        shortTx.executeWithoutResult(s -> {
            List<AfterSale> linked = afterSales.findByTenantIdAndRefundNoForUpdate(tenantId, refund.getRefundNo())
                    .map(List::of).orElse(List.of());
            for (AfterSale item : linked) {
                applyRefundStatus(item, refund);
            }
            if (linked.isEmpty() && refund.getIdempotencyKey() != null) {
                String key = refund.getIdempotencyKey();
                for (AfterSale item : afterSales.findByTenantIdAndOrderIdAndStatusInForUpdate(tenantId, refund.getOrderId(),
                        List.of("REFUNDING", "APPROVED"))) {
                    if (!isRefundType(item.getType())) continue;
                    if (key.equals("aftersale-" + item.getId())
                            || key.equals("aftersale-retry-" + item.getId())
                            || key.startsWith("aftersale-retry-" + item.getId() + "-")
                            || key.equals("aftersale-return-" + item.getId())) {
                        applyRefundStatus(item, refund);
                    }
                }
            }
        });
    }

    private void applyRefundStatus(AfterSale item, OrderRefund refund) {
        item.setRefundNo(refund.getRefundNo());
        item.setRefundStatus(refund.getStatus());
        item.setRefundAmountCent(refund.getAmountCent());
        item.setRefundError(refund.getErrorMessage());
        if ("SUCCESS".equals(refund.getStatus())) {
            boolean firstCompletion = !"REFUNDED".equals(item.getStatus());
            item.setStatus("REFUNDED");
            if (firstCompletion && Boolean.TRUE.equals(item.getRestoreStock()) && item.getOrderItemId() != null) {
                Order order = orders.findByIdAndTenantId(item.getOrderId(), item.getTenantId()).orElse(null);
                if (order != null && !"REFUNDED".equals(order.getStatus())) {
                    int quantity = orderItems.findByIdAndOrderId(item.getOrderItemId(), item.getOrderId())
                            .map(OrderItem::getQuantity).orElse(0);
                    orderService.restoreStockForItem(item.getTenantId(), item.getOrderId(),
                            item.getOrderItemId(), quantity);
                }
            }
        } else if ("FAILED".equals(refund.getStatus())) {
            item.setStatus("REFUND_FAILED");
        } else {
            item.setStatus("REFUNDING");
        }
        afterSales.save(item);
    }

    private void hydrateRefundErrors(Long tenantId, List<AfterSale> rows) {
        List<Long> orderIds = rows.stream().map(AfterSale::getOrderId).distinct().toList();
        if (orderIds.isEmpty()) return;
        Map<String, OrderRefund> byNo = new java.util.HashMap<>();
        for (Long orderId : orderIds) {
            for (OrderRefund refund : refunds.findByTenantIdAndOrderIdOrderByCreatedAtDesc(tenantId, orderId)) {
                byNo.put(refund.getRefundNo(), refund);
            }
        }
        for (AfterSale item : rows) {
            if (item.getRefundNo() == null) continue;
            OrderRefund r = byNo.get(item.getRefundNo());
            if (r != null) {
                // Self-heal a missed after-commit callback. Stock restoration is idempotent and
                // guarded by the order-item RESTORED marker; setting the status alone would make the
                // UI claim completion while leaving the warehouse count un-repaired.
                applyRefundStatus(item, r);
            }
        }
    }

    private Map<Long, String> orderNos(Long tenantId, List<AfterSale> rows) {
        if (rows.isEmpty()) return Map.of();
        return orders.findByIdInAndTenantId(
                rows.stream().map(AfterSale::getOrderId).collect(Collectors.toSet()), tenantId)
                .stream().collect(Collectors.toMap(order -> order.getId(), order -> order.getOrderNo()));
    }

    private boolean isRefundType(String type) {
        return "REFUND".equals(type) || "RETURN_REFUND".equals(type);
    }

    @Transactional
    public AfterSaleDtos.View submitReturn(Long tenantId, Long memberId, Long id,
                                           AfterSaleDtos.ReturnShipmentRequest request) {
        AfterSale item = afterSales.findByIdAndTenantIdAndMemberIdForUpdate(id, tenantId, memberId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "售后记录不存在"));
        if (!"WAIT_RETURN".equals(item.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "AFTER_SALE_STATE", "当前状态不能填写退货物流");
        }
        item.setReturnCompany(request.company().trim());
        item.setReturnTrackingNo(request.trackingNo().trim());
        item.setReturnedAt(Instant.now());
        item.setStatus("RETURNING");
        return AfterSaleDtos.View.from(item);
    }

    @Transactional
    public AfterSaleDtos.View shipExchange(Long tenantId, Long id, AfterSaleDtos.ShipExchangeRequest request) {
        AfterSale item = afterSales.findByIdAndTenantIdForUpdate(id, tenantId)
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
        return AfterSaleDtos.View.from(item);
    }

    private AfterSaleDtos.View view(Long tenantId, Long id) {
        AfterSale item = afterSales.findByIdAndTenantId(id, tenantId).orElseThrow();
        hydrateRefundErrors(tenantId, List.of(item));
        return AfterSaleDtos.View.from(item);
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
        return value == null ? "" : value.trim().substring(0, Math.min(max, value.trim().length()));
    }
}
