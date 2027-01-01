package com.linlituan.saas.wechat;

import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRefund;
import com.linlituan.saas.order.OrderRefundRepository;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
public class WechatPaymentReconciliationWorker {
    private static final Logger log = LoggerFactory.getLogger(WechatPaymentReconciliationWorker.class);
    private final Environment environment;
    private final OrderRepository orders;
    private final OrderRefundRepository refunds;
    private final OrderService orderService;
    private final WechatPaymentApi payments;
    private final WechatLatePaymentService latePayments;
    private final TenantWechatConfigService configs;

    public WechatPaymentReconciliationWorker(Environment environment, OrderRepository orders,
                                             OrderRefundRepository refunds, OrderService orderService,
                                             WechatPaymentApi payments, WechatLatePaymentService latePayments,
                                             TenantWechatConfigService configs) {
        this.environment = environment;
        this.orders = orders;
        this.refunds = refunds;
        this.orderService = orderService;
        this.payments = payments;
        this.latePayments = latePayments;
        this.configs = configs;
    }

    @Scheduled(fixedDelayString = "${app.wechat.payment-reconcile-ms:60000}",
            initialDelayString = "${app.wechat.payment-reconcile-initial-delay-ms:60000}")
    @ScheduledJobLocked(key = "wechat-payment-reconciliation", leaseSeconds = 300)
    public void reconcile() {
        if (!environment.getProperty("app.wechat.real-payment-enabled", Boolean.class, false)) return;
        reconcilePendingPayments();
        for (Order order : orders
                .findTop100ByPaymentModeAndLatePaymentAtIsNotNullAndPaymentReconciledAtIsNullOrderByLatePaymentAtAsc("WECHAT")) {
            compensate(order);
        }
        Instant cutoff = Instant.now().minus(7, ChronoUnit.DAYS);
        for (Order order : orders
                .findTop100ByStatusAndPaymentModeAndCancelledAtAfterAndPaymentReconciledAtIsNullOrderByCancelledAtAsc(
                        "CANCELLED", "WECHAT", cutoff)) {
            if (order.getLatePaymentAt() != null) {
                compensate(order);
                continue;
            }
            try {
                WechatPaymentApi.QueryResponse result = payments.query(order.getTenantId(), order.getOrderNo());
                if ("SUCCESS".equals(result.tradeState())) {
                    if (result.totalCent() != order.getPayAmountCent()) {
                        log.error("Late payment amount mismatch for order {}: expected {}, got {}",
                                order.getOrderNo(), order.getPayAmountCent(), result.totalCent());
                        continue;
                    }
                    compensate(order);
                } else if ("CLOSED".equals(result.tradeState())) {
                    orderService.markPaymentReconciled(order.getTenantId(), order.getId());
                } else if ("NOTPAY".equals(result.tradeState()) || "USERPAYING".equals(result.tradeState())) {
                    try { payments.close(order.getTenantId(), order.getOrderNo()); } catch (Exception ignored) { }
                }
            } catch (Exception ex) {
                log.warn("Payment reconciliation failed for order {}: {}", order.getOrderNo(), ex.getMessage());
            }
        }
    }

    private void reconcilePendingPayments() {
        Instant now = Instant.now();
        Instant activeSince = now.minus(24, ChronoUnit.HOURS);
        Instant graceBefore = now.minus(45, java.time.temporal.ChronoUnit.SECONDS);
        for (Order order : orders.findTop100ByStatusAndPaymentModeAndCreatedAtBetweenOrderByCreatedAtAsc(
                "PENDING", "WECHAT", activeSince, graceBefore)) {
            try {
                TenantWechatConfigService.RuntimeConfig config = configs.runtime(order.getTenantId());
                if (!config.paymentEnabled() || config.mock()) continue;
                WechatPaymentApi.QueryResponse result = payments.query(order.getTenantId(), order.getOrderNo());
                String state = result.tradeState();
                if ("SUCCESS".equals(state)) {
                    if (result.totalCent() != order.getPayAmountCent()) {
                        log.error("Pending order amount mismatch {}: expected {}, got {}",
                                order.getOrderNo(), order.getPayAmountCent(), result.totalCent());
                        continue;
                    }
                    orderService.pay(order.getTenantId(), order.getId());
                    log.info("Recovered paid order {} via active WeChat query", order.getOrderNo());
                } else if ("CLOSED".equals(state) || "REVOKED".equals(state) || "PAYERROR".equals(state)) {
                    orderService.cancel(order.getTenantId(), order.getId(), "微信支付单已关闭");
                }
            } catch (Exception ex) {
                log.warn("Pending payment reconciliation failed for {}: {}", order.getOrderNo(), ex.getMessage());
            }
        }
    }

    private void compensate(Order order) {
        try {
            OrderRefund refund = latePayments.compensate(order.getTenantId(), order.getId(), order.getPayAmountCent());
            if (refunds.findByTenantIdAndIdempotencyKey(order.getTenantId(), "late-payment-" + order.getId()).isEmpty()) {
                log.warn("Late payment refund task was not persisted for order {}", order.getOrderNo());
            } else if (refund != null) {
                log.info("Late payment compensated for order {} with refund {}", order.getOrderNo(), refund.getRefundNo());
            }
        } catch (Exception ex) {
            log.warn("Late payment compensation failed for order {}: {}", order.getOrderNo(), ex.getMessage());
        }
    }
}
