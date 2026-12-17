package com.linlituan.saas.order;

import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;
import java.util.Map;
import java.util.Set;

public enum OrderStatus {
    PENDING, PAID, DELIVERING, COMPLETED, CANCELLED, REFUNDED;
    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = Map.of(
            PENDING, Set.of(PAID, CANCELLED), PAID, Set.of(DELIVERING, COMPLETED, REFUNDED),
            DELIVERING, Set.of(COMPLETED, REFUNDED), COMPLETED, Set.of(REFUNDED),
            CANCELLED, Set.of(), REFUNDED, Set.of());
    public OrderStatus requireNext(OrderStatus next) {
        if (!TRANSITIONS.get(this).contains(next)) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "当前订单状态不允许该操作");
        }
        return next;
    }
    public static OrderStatus valueOf(Order order) { return valueOf(order.getStatus()); }
}
