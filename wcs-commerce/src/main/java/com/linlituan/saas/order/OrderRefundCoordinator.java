package com.linlituan.saas.order;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.risk.RiskControlService;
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
    private final RiskControlService risk;
    private final TransactionTemplate transactions;
    private final TransactionTemplate externalCalls;

    public OrderRefundCoordinator(OrderRepository orders, OrderRefundRepository refunds,
                                  @Lazy OrderService completion, RefundGatewayPort gateway,
                                  RiskControlService risk, PlatformTransactionManager transactionManager) {
        this.orders = orders;
        this.refunds = refunds;
        this.completion = completion;
        this.gateway = gateway;
        this.risk = risk;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.externalCalls = new TransactionTemplate(transactionManager);
        this.externalCalls.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
    }

    public OrderRefund request(Long tenantId, Long orderId, Long amountCent, String reason, String key) {
        return request(tenantId, orderId, amountCent, reason, key, false);
    }

    public OrderRefund requestLatePayment(Long tenantId, Long orderId, Long amountCent, String reason, String key) {
        return request(tenantId, orderId, amountCent, reason, key, true);
    }

    private OrderRefund request(Long tenantId, Long orderId, Long amountCent, String reason, String key,
                                boolean compensation) {
        Prepared prepared = transactions.execute(status -> prepare(
                tenantId, orderId, amountCent, reason, key, compensation));
        if (prepared == null || prepared.existing()) return refunds.findById(prepared.refundId()).orElseThrow();
        submit(prepared.refundId());
        return refunds.findById(prepared.refundId()).orElseThrow();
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
                transactions.executeWithoutResult(status -> remainProcessing(refundId, "微信响应未知，等待回调或查单"));
            } else {
                transactions.executeWithoutResult(status -> completion.confirmRefund(
                        submission.order().getTenantId(), submission.refund().getRefundNo(), false));
            }
            return;
        } catch (Exception ex) {
            transactions.executeWithoutResult(status -> remainProcessing(refundId, "微信响应未知，等待回调或查单"));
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

    private Prepared prepare(Long tenantId, Long orderId, Long amountCent, String reason, String key,
                             boolean compensation) {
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
        risk.check(tenantId, order.getMemberId(), "REFUND_REQUEST", "ORDER", String.valueOf(orderId));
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
        String refundReason = reason == null || reason.isBlank() ? "用户申请退款"
                : reason.trim().substring(0, Math.min(200, reason.trim().length()));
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
        if (refund == null || !"SUBMITTING".equals(refund.getStatus())) return;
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
