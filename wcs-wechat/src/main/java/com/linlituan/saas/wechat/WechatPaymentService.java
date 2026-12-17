package com.linlituan.saas.wechat;

import com.fasterxml.jackson.databind.JsonNode;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderRefund;
import com.linlituan.saas.order.OrderService;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class WechatPaymentService {
    private final Environment environment;
    private final OrderRepository orders;
    private final MemberRepository members;
    private final OrderService orderService;
    private final TenantWechatConfigService tenantConfigs;
    private final WechatPaymentApi paymentApi;
    private final WechatLatePaymentService latePayments;

    public WechatPaymentService(Environment environment, OrderRepository orders,
                                MemberRepository members, OrderService orderService,
                                TenantWechatConfigService tenantConfigs, WechatPaymentApi paymentApi,
                                WechatLatePaymentService latePayments) {
        this.environment = environment;
        this.orders = orders;
        this.members = members;
        this.orderService = orderService;
        this.tenantConfigs = tenantConfigs;
        this.paymentApi = paymentApi;
        this.latePayments = latePayments;
    }

    public Map<String, Object> pay(Long tenantId, Long memberId, Long orderId) {
        Order order = memberOrder(tenantId, memberId, orderId);
        if ("PAID".equals(order.getStatus())) return Map.of("alreadyPaid", true, "orderId", orderId);
        if (!"PENDING".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "当前订单状态不允许支付");
        }
        TenantWechatConfigService.RuntimeConfig config = tenantConfigs.runtime(tenantId);
        if (config.mock()) {
            orderService.pay(tenantId, orderId);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("mock", true);
            result.put("orderId", orderId);
            result.put("timeStamp", String.valueOf(Instant.now().getEpochSecond()));
            result.put("nonceStr", UUID.randomUUID().toString().replace("-", ""));
            result.put("package", "prepay_id=mock_" + order.getOrderNo());
            result.put("signType", "RSA");
            result.put("paySign", "MOCK_SIGN");
            return result;
        }
        if (!environment.getProperty("app.wechat.real-payment-enabled", Boolean.class, false)
                || !config.paymentEnabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_DISABLED", "该租户未启用真实微信支付");
        }
        Member member = members.findByIdAndTenantId(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        return paymentApi.createJsapi(tenantId, order, member.getOpenid());
    }

    public Map<String, Object> syncOrder(Long tenantId, Long memberId, Long orderId) {
        Order order = memberOrder(tenantId, memberId, orderId);
        if ("PAID".equals(order.getStatus())) {
            return Map.of("orderId", orderId, "status", "PAID", "alreadyPaid", true);
        }
        if ("CANCELLED".equals(order.getStatus()) && "WECHAT".equals(order.getPaymentMode())) {
            WechatPaymentApi.QueryResponse query = paymentApi.query(tenantId, order.getOrderNo());
            if ("SUCCESS".equals(query.tradeState())) {
                if (query.totalCent() != order.getPayAmountCent()) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY, "PAY_AMOUNT", "微信支付金额与订单不符");
                }
                OrderRefund refund = latePayments.compensate(tenantId, orderId, query.totalCent());
                return Map.of("orderId", orderId, "status", "CANCELLED", "compensating", true,
                        "refundStatus", refund.getStatus());
            }
            return Map.of("orderId", orderId, "status", order.getStatus(), "tradeState", query.tradeState());
        }
        if (!"PENDING".equals(order.getStatus())) {
            return Map.of("orderId", orderId, "status", order.getStatus());
        }
        WechatPaymentApi.QueryResponse query = paymentApi.query(tenantId, order.getOrderNo());
        if ("SUCCESS".equals(query.tradeState())) {
            if (query.totalCent() != order.getPayAmountCent()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "PAY_AMOUNT", "微信支付金额与订单不符");
            }
            orderService.pay(tenantId, orderId);
            return Map.of("orderId", orderId, "status", "PAID");
        }
        return Map.of("orderId", orderId, "status", query.tradeState());
    }

    public WechatPaymentApi.VerifiedNotification verifyNotify(HttpHeaders headers, String rawBody) {
        return paymentApi.verifyNotify(headers, rawBody);
    }

    private Order memberOrder(Long tenantId, Long memberId, Long orderId) {
        return orders.findByIdAndTenantId(orderId, tenantId)
                .filter(order -> memberId.equals(order.getMemberId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
    }
}
