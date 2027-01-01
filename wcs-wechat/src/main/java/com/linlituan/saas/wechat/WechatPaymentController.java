package com.linlituan.saas.wechat;

import com.fasterxml.jackson.databind.JsonNode;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRefund;
import com.linlituan.saas.order.OrderRefundRepository;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/wx")
public class WechatPaymentController {
    private static final Logger log = LoggerFactory.getLogger(WechatPaymentController.class);
    private final WechatPaymentService payments;
    private final Environment environment;
    private final OrderRepository orders;
    private final OrderRefundRepository refunds;
    private final OrderService orderService;
    private final WechatLatePaymentService latePayments;

    public WechatPaymentController(WechatPaymentService payments, Environment environment,
                                   OrderRepository orders, OrderRefundRepository refunds,
                                   OrderService orderService, WechatLatePaymentService latePayments) {
        this.payments = payments;
        this.environment = environment;
        this.orders = orders;
        this.refunds = refunds;
        this.orderService = orderService;
        this.latePayments = latePayments;
    }

    @PostMapping("/pay/notify")
    public org.springframework.http.ResponseEntity<Map<String, String>> notify(@RequestHeader HttpHeaders headers,
                                                                              @RequestBody(required = false) String rawBody) {
        try {
            WechatPaymentApi.VerifiedNotification notification =
                    payments.verifyNotify(headers, rawBody == null ? "" : rawBody);
            JsonNode payload = notification.payload();
            if (!"SUCCESS".equals(payload.path("trade_state").asText())) {
                return org.springframework.http.ResponseEntity.ok(Map.of("code", "SUCCESS", "message", "忽略非成功状态"));
            }
            String orderNo = payload.path("out_trade_no").asText();
            long amount = payload.path("amount").path("total").asLong(-1);
            Order order = orders.findByTenantIdAndOrderNo(notification.tenantId(), orderNo)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "订单不存在"));
            if (amount != order.getPayAmountCent()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "PAY_AMOUNT", "支付金额与订单不符");
            }
            if ("CANCELLED".equals(order.getStatus())) {
                latePayments.compensate(order.getTenantId(), order.getId(), amount);
            } else if ("PENDING".equals(order.getStatus())) {
                orderService.pay(order.getTenantId(), order.getId());
            } else if (order.getPaidAt() == null) {
                throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "订单状态不允许支付");
            }
            return org.springframework.http.ResponseEntity.ok(Map.of("code", "SUCCESS", "message", "成功"));
        } catch (ApiException ex) {
            log.warn("WeChat payment notification rejected ({}): {}", ex.getCode(), ex.getMessage());
            org.springframework.http.HttpStatus status = ex.getCode() != null && ex.getCode().startsWith("PAY_SIGNATURE")
                    || ex.getCode() != null && ex.getCode().equals("PAY_CERT")
                    ? HttpStatus.BAD_REQUEST : HttpStatus.INTERNAL_SERVER_ERROR;
            return org.springframework.http.ResponseEntity.status(status)
                    .body(Map.of("code", "FAIL", "message", "支付回调处理失败"));
        } catch (Exception ex) {
            log.warn("WeChat payment notification rejected: {}", ex.getMessage());
            return org.springframework.http.ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("code", "FAIL", "message", "支付回调处理异常，请稍后重试"));
        }
    }

    @PostMapping("/refund/notify")
    public org.springframework.http.ResponseEntity<Map<String, String>> refundNotify(@RequestHeader HttpHeaders headers,
                                                                                    @RequestBody(required = false) String rawBody) {
        try {
            if (!environment.getProperty("app.wechat.real-payment-enabled", Boolean.class, false)) {
                return org.springframework.http.ResponseEntity.ok(Map.of("code", "SUCCESS", "message", "真实支付未启用，已忽略回调"));
            }
            WechatPaymentApi.VerifiedNotification notification =
                    payments.verifyNotify(headers, rawBody == null ? "" : rawBody);
            JsonNode payload = notification.payload();
            String refundNo = payload.path("out_refund_no").asText();
            String status = payload.path("refund_status").asText();
            OrderRefund refund = refunds.findByTenantIdAndRefundNo(notification.tenantId(), refundNo)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "退款记录不存在"));
            long refundedAmount = payload.path("amount").path("refund").asLong(-1);
            long paidAmount = payload.path("amount").path("total").asLong(-1);
            if (refundedAmount > 0 && refundedAmount != refund.getAmountCent()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "REFUND_AMOUNT", "退款回调金额与退款单不符");
            }
            Order refundOrder = orders.findByIdAndTenantId(refund.getOrderId(), notification.tenantId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "订单不存在"));
            if (paidAmount > 0 && paidAmount != refundOrder.getPayAmountCent()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "REFUND_AMOUNT", "退款回调原订单金额不符");
            }
            boolean success = "SUCCESS".equals(status);
            if (!success && !"CLOSED".equals(status) && !"ABNORMAL".equals(status)) {
                return org.springframework.http.ResponseEntity.ok(Map.of("code", "SUCCESS", "message", "退款处理中"));
            }
            orderService.confirmRefund(refund.getTenantId(), refundNo, success);
            return org.springframework.http.ResponseEntity.ok(Map.of("code", "SUCCESS", "message", "成功"));
        } catch (Exception ex) {
            log.warn("WeChat refund notification rejected: {}", ex.getMessage());
            return org.springframework.http.ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("code", "FAIL", "message", "退款回调处理异常，请稍后重试"));
        }
    }
}
