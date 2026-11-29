package com.linlituan.saas.wechat;

import com.linlituan.saas.order.PaymentModePort;
import org.springframework.stereotype.Service;

@Service
public class WechatPaymentModeProvider implements PaymentModePort {
    private final TenantWechatConfigService configs;

    public WechatPaymentModeProvider(TenantWechatConfigService configs) {
        this.configs = configs;
    }

    @Override
    public String mode(Long tenantId) {
        return configs.runtime(tenantId).mock() ? "WECHAT_MOCK" : "WECHAT";
    }
}
