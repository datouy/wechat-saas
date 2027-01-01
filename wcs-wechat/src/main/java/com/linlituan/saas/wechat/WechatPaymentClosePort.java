package com.linlituan.saas.wechat;

import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.PaymentClosePort;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

@Service
public class WechatPaymentClosePort implements PaymentClosePort {
    private final WechatPaymentApi payments;
    private final TenantWechatConfigService configs;
    private final Environment environment;

    public WechatPaymentClosePort(WechatPaymentApi payments, TenantWechatConfigService configs,
                                  Environment environment) {
        this.payments = payments;
        this.configs = configs;
        this.environment = environment;
    }

    @Override
    public void close(Long tenantId, Order order) {
        if (!"WECHAT".equals(order.getPaymentMode())) return;
        TenantWechatConfigService.RuntimeConfig config = configs.runtime(tenantId);
        if (!environment.getProperty("app.wechat.real-payment-enabled", Boolean.class, false)
                || config.mchId() == null || config.mchId().isBlank()) return;
        try {
            payments.close(tenantId, order.getOrderNo());
        } catch (Exception ignored) {
            // The reconciliation worker retries closure; local cancellation stays non-fatal.
        }
    }
}
