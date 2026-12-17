package com.linlituan.saas.wechat;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRefund;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class WechatLatePaymentService {
    private final OrderRepository orders;
    private final OrderService orderService;

    public WechatLatePaymentService(OrderRepository orders, OrderService orderService) {
        this.orders = orders;
        this.orderService = orderService;
    }

    public OrderRefund compensate(Long tenantId, Long orderId, long amountCent) {
        Order order = orders.findByIdAndTenantId(orderId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "订单不存在"));
        if (!"CANCELLED".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "仅已取消订单需要迟到支付补偿");
        }
        if (amountCent != order.getPayAmountCent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAY_AMOUNT", "支付金额与订单不符");
        }
        return orderService.compensateLatePayment(tenantId, orderId);
    }
}
