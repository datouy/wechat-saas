package com.linlituan.saas.order;

/** Asks the payment provider whether a pending order has already been paid or closed. */
public interface PaymentReconcilePort {
    boolean reconcilePending(Long tenantId, Long orderId);
}
