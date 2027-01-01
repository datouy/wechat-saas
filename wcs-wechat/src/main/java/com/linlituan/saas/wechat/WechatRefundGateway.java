package com.linlituan.saas.wechat;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.RefundGatewayPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class WechatRefundGateway implements RefundGatewayPort {
    private final TenantWechatConfigService configs;
    private final WechatPaymentApi paymentApi;
    private final Environment environment;

    public WechatRefundGateway(TenantWechatConfigService configs, WechatPaymentApi paymentApi,
                               Environment environment) {
        this.configs = configs;
        this.paymentApi = paymentApi;
        this.environment = environment;
    }

    @Override
    public Result refund(Long tenantId, Order order, String refundNo, long amountCent, String reason) {
        String paymentMode = order.getPaymentMode();
        if ("MOCK".equals(paymentMode) || "WECHAT_MOCK".equals(paymentMode)) {
            // Orders created in simulation mode must never send a real refund to WeChat, and must not
            // fail when the merchant later flips the tenant simulation switch.
            return Result.success();
        }
        if (!"WECHAT".equals(paymentMode)) return Result.success();
        TenantWechatConfigService.RuntimeConfig config = configs.runtime(tenantId);
        if (!environment.getProperty("app.wechat.real-payment-enabled", Boolean.class, false)
                || !config.paymentEnabled() || config.mock() || blank(config.mchId()) || blank(config.privateKey())) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_DISABLED",
                    "真实微信支付尚未就绪，退款已挂起，完成支付配置并开启后系统会自动重试");
        }
        WechatPaymentApi.RefundResponse response = paymentApi.refund(tenantId, order, refundNo,
                amountCent, reason);
        if ("SUCCESS".equals(response.status())) return Result.success();
        if ("PROCESSING".equals(response.status())) return Result.processing();
        throw new ApiException(HttpStatus.BAD_GATEWAY, "WECHAT_REFUND",
                "微信退款状态异常: " + response.status());
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
