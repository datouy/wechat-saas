package com.linlituan.saas.aftersale;

import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderLifecycleListener;
import com.linlituan.saas.order.OrderRefund;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

@Component
public class AfterSaleRefundListener implements OrderLifecycleListener {
    private final AfterSaleService afterSales;

    public AfterSaleRefundListener(@Lazy AfterSaleService afterSales) {
        this.afterSales = afterSales;
    }

    @Override
    public void onRefundStatusChanged(OrderRefund refund, boolean success) {
        afterSales.onRefundStatusChanged(refund.getTenantId(), refund, success);
    }

    @Override
    public void onRefunded(Order order, long refundAmountCent, boolean fullRefund) {
        // Item-level callbacks are handled via onRefundStatusChanged.
    }
}
