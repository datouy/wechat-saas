package com.linlituan.saas.order;

public interface OrderLifecycleListener {
    default void onPaid(Order order) {
    }

    default void onLatePaid(Order order) {
    }

    default void onRefunded(Order order, long refundAmountCent, boolean fullRefund) {
    }

    /** Called after an individual refund transitions to SUCCESS or FAILED (including async callbacks). */
    default void onRefundStatusChanged(OrderRefund refund, boolean success) {
    }

    default void onCancelled(Order order) {
    }
}
