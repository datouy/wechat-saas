package com.linlituan.saas.wechat;

import com.linlituan.saas.order.OrderRefund;
import com.linlituan.saas.order.OrderRefundRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.order.OrderRefundCoordinator;
import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RefundReconciliationWorker {
    private static final Logger log = LoggerFactory.getLogger(RefundReconciliationWorker.class);
    private final OrderRefundRepository refunds;
    private final WechatPaymentApi paymentApi;
    private final OrderService orders;
    private final OrderRefundCoordinator coordinator;
    @org.springframework.beans.factory.annotation.Autowired
    private com.linlituan.saas.order.OrderRepository orderRepo;

    public RefundReconciliationWorker(OrderRefundRepository refunds, WechatPaymentApi paymentApi,
                                      OrderService orders, OrderRefundCoordinator coordinator) {
        this.refunds = refunds;
        this.paymentApi = paymentApi;
        this.orders = orders;
        this.coordinator = coordinator;
    }

    @Scheduled(fixedDelayString = "${app.refund.poll-ms:60000}",
            initialDelayString = "${app.refund.initial-delay-ms:60000}")
    @ScheduledJobLocked(key = "refund-reconciliation", leaseSeconds = 300)
    public void reconcile() {
        coordinator.recoverIncomplete();
        for (OrderRefund refund : refunds.findTop50ByStatusOrderByCreatedAtAsc("PROCESSING")) {
            try {
                WechatPaymentApi.RefundResponse result = paymentApi.queryRefund(
                        refund.getTenantId(), refund.getRefundNo());
                if ("SUCCESS".equals(result.status())) {
                    orders.confirmRefund(refund.getTenantId(), refund.getRefundNo(), true);
                } else if ("CLOSED".equals(result.status()) || "ABNORMAL".equals(result.status())) {
                    orders.confirmRefund(refund.getTenantId(), refund.getRefundNo(), false);
                } else if ("NOT_FOUND".equals(result.status())) {
                    // WeChat never received this refund. Re-submit the SAME out_refund_no so WeChat deduplicates.
                    var order = orderRepo.findByIdAndTenantId(refund.getOrderId(), refund.getTenantId()).orElse(null);
                    if (order != null) {
                        refunds.findByIdForUpdate(refund.getId()).ifPresent(row -> {
                            if ("PROCESSING".equals(row.getStatus())) {
                                row.setStatus("REQUESTED");
                                row.setSubmittingAt(null);
                                refunds.saveAndFlush(row);
                            }
                        });
                        coordinator.submit(refund.getId());
                    }
                }
            } catch (Exception ex) {
                log.warn("Refund reconciliation failed for {}: {}", refund.getRefundNo(), ex.getMessage());
            }
        }
    }
}
