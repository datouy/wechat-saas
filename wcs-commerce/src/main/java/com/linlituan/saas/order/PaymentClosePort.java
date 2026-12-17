package com.linlituan.saas.order;

public interface PaymentClosePort {
    void close(Long tenantId, Order order);
}
