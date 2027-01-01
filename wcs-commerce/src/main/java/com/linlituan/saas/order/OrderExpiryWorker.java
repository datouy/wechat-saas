package com.linlituan.saas.order;

import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
public class OrderExpiryWorker {
    private static final Logger log = LoggerFactory.getLogger(OrderExpiryWorker.class);
    private final OrderRepository orders;
    private final OrderService orderService;
    private final java.util.List<PaymentReconcilePort> reconcilePorts;
    private final long expireMinutes;

    public OrderExpiryWorker(OrderRepository orders, OrderService orderService,
                             @Value("${app.order.expire-minutes:30}") long expireMinutes,
                             java.util.List<PaymentReconcilePort> reconcilePorts) {
        this.orders = orders;
        this.orderService = orderService;
        this.expireMinutes = Math.max(5, expireMinutes);
        this.reconcilePorts = reconcilePorts;
    }

    @Scheduled(fixedDelayString = "${app.order.poll-ms:60000}",
            initialDelayString = "${app.order.initial-delay-ms:60000}")
    @ScheduledJobLocked(key = "order-expiry", leaseSeconds = 300)
    public void cancelExpiredOrders() {
        for (Order order : orders.findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(
                "PENDING", Instant.now().minus(expireMinutes, ChronoUnit.MINUTES))) {
            try {
                // Before expiring a real WeChat order, ask WeChat for the truth so a missed
                // notify callback never cancels an order the customer already paid for.
                for (PaymentReconcilePort port : reconcilePorts) {
                    try {
                        port.reconcilePending(order.getTenantId(), order.getId());
                    } catch (Exception ex) {
                        log.warn("Pre-expiry payment check failed for {}: {}", order.getOrderNo(), ex.getMessage());
                    }
                }
                orderService.cancel(order.getTenantId(), order.getId(), "订单支付超时自动取消");
            } catch (Exception ex) {
                log.warn("Failed to cancel expired order {}: {}", order.getOrderNo(), ex.getMessage());
            }
        }
    }
}
