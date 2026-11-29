package com.linlituan.saas.wechat;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@ConditionalOnProperty(name = "app.sms.provider", havingValue = "mock", matchIfMissing = true)
public class MockSmsGateway implements SmsGateway {
    @Override
    public String send(String phone, String content) {
        return "MOCK-SMS-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
