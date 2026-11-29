package com.linlituan.saas.wechat;

import com.linlituan.saas.order.OrderRefund;
import com.linlituan.saas.order.OrderRefundRepository;
import com.linlituan.saas.order.OrderService;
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

    public RefundReconciliationWorker(OrderRefundRepository refunds, WechatPaymentApi paymentApi,
                                      OrderService orders) {
        this.refunds = refunds;
        this.paymentApi = paymentApi;
        this.orders = orders;
    }

    @Scheduled(fixedDelayString = "${app.refund.poll-ms:60000}",
            initialDelayString = "${app.refund.initial-delay-ms:60000}")
    public void reconcile() {
        for (OrderRefund refund : refunds.findTop50ByStatusOrderByCreatedAtAsc("PROCESSING")) {
            try {
                WechatPaymentApi.RefundResponse result = paymentApi.queryRefund(
                        refund.getTenantId(), refund.getRefundNo());
                if ("SUCCESS".equals(result.status())) {
                    orders.confirmRefund(refund.getTenantId(), refund.getRefundNo(), true);
                } else if ("CLOSED".equals(result.status()) || "ABNORMAL".equals(result.status())) {
                    orders.confirmRefund(refund.getTenantId(), refund.getRefundNo(), false);
                }
            } catch (Exception ex) {
                log.warn("Refund reconciliation failed for {}: {}", refund.getRefundNo(), ex.getMessage());
            }
        }
    }
}
