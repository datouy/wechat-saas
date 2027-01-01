package com.linlituan.saas.wechat;

import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.PaymentReconcilePort;
import org.springframework.stereotype.Component;

@Component
public class WechatPaymentReconcileAdapter implements PaymentReconcilePort {
    private final WechatPaymentService payments;
    private final com.linlituan.saas.order.OrderRepository orders;

    public WechatPaymentReconcileAdapter(WechatPaymentService payments,
                                         com.linlituan.saas.order.OrderRepository orders) {
        this.payments = payments;
        this.orders = orders;
    }

    @Override
    public boolean reconcilePending(Long tenantId, Long orderId) {
        Order order = orders.findByIdAndTenantId(orderId, tenantId).orElse(null);
        if (order == null) return false;
        return "PAID".equals(payments.reconcilePending(order).get("status"));
    }
}
