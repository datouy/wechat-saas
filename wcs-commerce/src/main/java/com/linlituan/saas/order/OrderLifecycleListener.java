package com.linlituan.saas.order;

public interface OrderLifecycleListener {
    default void onPaid(Order order) {
    }

    default void onRefunded(Order order, long refundAmountCent, boolean fullRefund) {
    }

    default void onCancelled(Order order) {
    }
}
