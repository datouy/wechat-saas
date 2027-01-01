package com.linlituan.saas.order;

import com.linlituan.saas.common.ApiException;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Set;

@Service
public class OrderRefundCoordinator {
    private final OrderRepository orders;
    private final OrderRefundRepository refunds;
    private final OrderService completion;
    private final RefundGatewayPort gateway;
    private final TransactionTemplate transactions;
    private final TransactionTemplate externalCalls;

    public OrderRefundCoordinator(OrderRepository orders, OrderRefundRepository refunds,
                                  @Lazy OrderService completion, RefundGatewayPort gateway,
                                  PlatformTransactionManager transactionManager) {
        this.orders = orders;
        this.refunds = refunds;
        this.completion = completion;
        this.gateway = gateway;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.externalCalls = new TransactionTemplate(transactionManager);
        this.externalCalls.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
    }

    public OrderRefund request(Long tenantId, Long orderId, Long amountCent, String reason, String key) {
        return request(tenantId, orderId, amountCent, reason, key, null);
    }

    public OrderRefund request(Long tenantId, Long orderId, Long amountCent, String reason, String key,
                               Boolean restoreStock) {
        return requestInternal(tenantId, orderId, amountCent, reason, key, false, restoreStock);
    }

    public OrderRefund requestLatePayment(Long tenantId, Long orderId, Long amountCent, String reason, String key) {
        return requestInternal(tenantId, orderId, amountCent, reason, key, true, false);
    }

    /**
     * Orchestration never holds an outer transaction open: a caller such as after-sale approval may
     * already have a MySQL REPEATABLE READ snapshot. Suspending it guarantees the refund row committed
     * by the inner transaction is visible when we read the final result back.
     */
    private OrderRefund requestInternal(Long tenantId, Long orderId, Long amountCent, String reason, String key,
                                        boolean compensation, Boolean restoreStock) {
        return externalCalls.execute(status -> {
            Prepared prepared = transactions.execute(s -> prepare(
                    tenantId, orderId, amountCent, reason, key, compensation, restoreStock));
            if (prepared != null && !prepared.existing()) {
                submit(prepared.refundId());
            }
            if (prepared == null) {
                throw new IllegalStateException("退款单创建失败");
            }
            Long refundId = prepared.refundId();
            return transactions.execute(s -> refunds.findById(refundId)
                    .orElseThrow(() -> new IllegalStateException("退款单不存在")));
        });
    }

    public void submit(Long refundId) {
        Submission submission = transactions.execute(status -> beginSubmit(refundId));
        if (submission == null) return;
        RefundGatewayPort.Result result;
        try {
            result = externalCalls.execute(status -> gateway.refund(submission.order().getTenantId(),
                    submission.order(), submission.refund().getRefundNo(), submission.refund().getAmountCent(),
                    submission.refund().getReason()));
            if (result == null) throw new IllegalStateException("refund gateway returned no result");
        } catch (ApiException ex) {
            if (ex.getStatus().is5xxServerError()) {
                String message = ex.getMessage() == null ? "退款渠道暂不可用，系统将持续重试"
                        : ex.getMessage().substring(0, Math.min(200, ex.getMessage().length()));
                transactions.executeWithoutResult(status -> remainProcessing(refundId, message));
            } else {
                String message = ex.getMessage() == null ? "退款被渠道拒绝"
                        : ex.getMessage().substring(0, Math.min(200, ex.getMessage().length()));
                transactions.executeWithoutResult(status -> completion.confirmRefund(
                        submission.order().getTenantId(), submission.refund().getRefundNo(), false, message));
            }
            return;
        } catch (Exception ex) {
            transactions.executeWithoutResult(status -> remainProcessing(refundId, "退款响应超时，系统正在自动核实结果"));
            return;
        }
        if (result.successful()) {
            transactions.executeWithoutResult(status -> completion.confirmRefund(
                    submission.order().getTenantId(), submission.refund().getRefundNo(), true));
        } else {
            transactions.executeWithoutResult(status -> remainProcessing(refundId, null));
        }
    }

    public void recoverIncomplete() {
        // A crash in SUBMITTING leaves the remote outcome unknown. Query WeChat instead of
        // issuing the same refund request again.
        for (OrderRefund refund : refunds.findTop100ByStatusAndSubmittingAtBeforeOrderByCreatedAtAsc(
                "SUBMITTING", Instant.now().minusSeconds(30))) {
            transactions.executeWithoutResult(status -> remainProcessing(refund.getId(), "退款结果未知，等待回调或查单"));
        }
        for (OrderRefund refund : refunds.findTop100ByStatusOrderByCreatedAtAsc("REQUESTED")) {
            try { submit(refund.getId()); }
            catch (Exception ignored) { /* Query-based reconciliation remains available. */ }
        }
    }

    public OrderRefund retryFailed(Long tenantId, Long orderId, Long refundId) {
        return externalCalls.execute(status -> {
            Long id = transactions.execute(s -> resetFailed(tenantId, orderId, refundId));
            if (id != null) submit(id);
            return transactions.execute(s -> refunds.findById(refundId)
                    .orElseThrow(() -> new IllegalStateException("退款单不存在")));
        });
    }

    private Long resetFailed(Long tenantId, Long orderId, Long refundId) {
        Order order = orders.findByIdAndTenantIdForUpdate(orderId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        OrderRefund refund = refunds.findByIdForUpdate(refundId)
                .filter(item -> item.getTenantId().equals(tenantId) && item.getOrderId().equals(orderId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "退款记录不存在"));
        if (!"FAILED".equals(refund.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_STATE", "仅退款失败的记录可以重试");
        }
        long processing = order.getRefundProcessingAmountCent() == null ? 0 : order.getRefundProcessingAmountCent();
        long refunded = order.getRefundedAmountCent() == null ? 0 : order.getRefundedAmountCent();
        if (refunded + processing + refund.getAmountCent() > order.getPayAmountCent()) {
            throw new ApiException(HttpStatus.CONFLICT, "REFUND_AMOUNT", "订单剩余可退金额不足，请重新核对后再退款");
        }
        refund.setStatus("REQUESTED");
        refund.setErrorMessage(null);
        refund.setSubmittingAt(null);
        refunds.saveAndFlush(refund);
        order.setRefundProcessingAmountCent(processing + refund.getAmountCent());
        orders.save(order);
        return refund.getId();
    }

    public OrderRefund findByIdAndTenant(Long refundId, Long tenantId) {
        return externalCalls.execute(status -> transactions.execute(s ->
                refunds.findById(refundId)
                        .filter(item -> item.getTenantId().equals(tenantId))
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "退款记录不存在"))));
    }

    private Prepared prepare(Long tenantId, Long orderId, Long amountCent, String reason, String key,
                             boolean compensation, Boolean restoreStock) {
        String normalized = normalizeKey(key);
        if (normalized != null) {
            // Do not take a gap lock before the order lock. Concurrent requests for
            // a not-yet-created key would otherwise deadlock with the insert below.
            Prepared existing = existing(tenantId, orderId, amountCent, normalized, false);
            if (existing != null) return existing;
        }
        Order order = orders.findByIdAndTenantIdForUpdate(orderId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (normalized != null) {
            // The first lookup may precede another transaction's commit. Re-read
            // after waiting for the order lock so a duplicate cannot fail on amount.
            Prepared existing = existing(tenantId, orderId, amountCent, normalized, true);
            if (existing != null) return existing;
        }
        // Merchant-approved refunds and late-payment compensation are fulfilment obligations;
        // never block them with the member refund-request anti-fraud throttle.
        boolean lateCompensation = compensation && "CANCELLED".equals(order.getStatus())
                && order.getLatePaymentAt() != null;
        if (!Set.of("PAID", "DELIVERING", "COMPLETED").contains(order.getStatus()) && !lateCompensation) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "当前订单状态不支持退款");
        }
        long refunded = order.getRefundedAmountCent() == null ? 0 : order.getRefundedAmountCent();
        long processing = order.getRefundProcessingAmountCent() == null ? 0 : order.getRefundProcessingAmountCent();
        long refundable = order.getPayAmountCent() - refunded - processing;
        long target = amountCent == null ? refundable : amountCent;
        if (target <= 0 || target > refundable) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REFUND_AMOUNT", "退款金额超过可退金额");
        }
        String refundReason = reason == null || reason.isBlank() ? "订单退款"
                : reason.trim().substring(0, Math.min(80, reason.trim().length()));
        String refundNo = "RF" + sha256(order.getOrderNo() + "|" + target + "|" + refunded + "|" + processing)
                .substring(0, 32).toUpperCase();
        OrderRefund refund = new OrderRefund();
        refund.setTenantId(tenantId);
        refund.setOrderId(orderId);
        refund.setOrderNo(order.getOrderNo());
        refund.setRefundNo(refundNo);
        refund.setAmountCent(target);
        refund.setRequestedAmountCent(amountCent);
        refund.setReason(refundReason);
        refund.setStatus("REQUESTED");
        refund.setIdempotencyKey(normalized);
        refund.setCompensation(lateCompensation);
        refund.setRestoreStock(lateCompensation ? Boolean.FALSE : restoreStock);
        refund = refunds.saveAndFlush(refund);
        order.setRefundProcessingAmountCent(processing + target);
        orders.save(order);
        return new Prepared(refund.getId(), false);
    }

    private Submission beginSubmit(Long refundId) {
        OrderRefund snapshot = refunds.findById(refundId).orElse(null);
        if (snapshot == null) return null;
        // All refund writers acquire the order before the refund row. Keeping the
        // same lock order avoids deadlocks between preparation, submission and callback confirmation.
        Order order = orders.findByIdAndTenantIdForUpdate(snapshot.getOrderId(), snapshot.getTenantId()).orElseThrow();
        OrderRefund refund = refunds.findByIdForUpdate(refundId).orElse(null);
        if (refund == null || ("SUBMITTING".equals(refund.getStatus())
                && refund.getSubmittingAt() != null
                && refund.getSubmittingAt().isAfter(Instant.now().minusSeconds(90)))) return null;
        if (!"REQUESTED".equals(refund.getStatus()) && !"SUBMITTING".equals(refund.getStatus())) return null;
        refund.setStatus("SUBMITTING");
        refund.setSubmittingAt(Instant.now());
        refunds.saveAndFlush(refund);
        return new Submission(refund, order);
    }

    private Prepared existing(Long tenantId, Long orderId, Long amountCent, String key, boolean locked) {
        var candidate = locked
                ? refunds.findByTenantIdAndIdempotencyKeyForUpdate(tenantId, key)
                : refunds.findByTenantIdAndIdempotencyKey(tenantId, key);
        return candidate.map(existing -> {
            if (!existing.getOrderId().equals(orderId)
                    || !java.util.Objects.equals(existing.getRequestedAmountCent(), amountCent)) {
                throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT", "幂等键已用于其他退款请求");
            }
            return new Prepared(existing.getId(), true);
        }).orElse(null);
    }

    private void remainProcessing(Long refundId, String message) {
        OrderRefund refund = refunds.findByIdForUpdate(refundId).orElse(null);
        if (refund == null || (!"SUBMITTING".equals(refund.getStatus()) && !"PROCESSING".equals(refund.getStatus()))) return;
        refund.setStatus("PROCESSING");
        refund.setErrorMessage(message);
        refunds.save(refund);
    }


    private String normalizeKey(String key) {
        if (key == null || key.isBlank()) return null;
        String trimmed = key.trim();
        if (trimmed.length() > 96) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY", "幂等键过长");
        }
        return trimmed;
    }

    private String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (byte b : hash) out.append(String.format("%02x", b));
            return out.toString();
        } catch (Exception ex) { throw new IllegalStateException("SHA-256 unavailable", ex); }
    }

    private record Prepared(Long refundId, boolean existing) { }
    private record Submission(OrderRefund refund, Order order) { }
}
