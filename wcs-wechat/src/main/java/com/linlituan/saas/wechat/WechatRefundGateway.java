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
        if (!"WECHAT".equals(order.getPaymentMode())) return Result.success();
        TenantWechatConfigService.RuntimeConfig config = configs.runtime(tenantId);
        if (!environment.getProperty("app.wechat.real-payment-enabled", Boolean.class, false)
                || !config.paymentEnabled() || config.mock()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_DISABLED", "该租户未启用真实微信支付");
        }
        WechatPaymentApi.RefundResponse response = paymentApi.refund(tenantId, order, refundNo,
                amountCent, reason);
        if ("SUCCESS".equals(response.status())) return Result.success();
        if ("PROCESSING".equals(response.status())) return Result.processing();
        throw new ApiException(HttpStatus.BAD_GATEWAY, "WECHAT_REFUND",
                "微信退款状态异常: " + response.status());
    }
}
