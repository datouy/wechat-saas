package com.linlituan.saas;

import com.linlituan.saas.config.ProductionSafetyVerifier;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductionSafetyVerifierTest {
    @Test
    void reportsMockIntegrationsAndWeakSecrets() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.seed.enabled", "true")
                .withProperty("app.jwt.secret", "short")
                .withProperty("app.security.secret-encryption-key", "change-me")
                .withProperty("app.observability.metrics-token", "short")
                .withProperty("app.bootstrap.platform-password", "replace-with-password")
                .withProperty("spring.datasource.password", "123456")
                .withProperty("app.cors.allowed-origins", "*")
                .withProperty("app.storage.public-base-url", "http://localhost")
                .withProperty("app.wechat.mock", "true")
                .withProperty("app.wechat.real-payment-enabled", "false")
                .withProperty("app.sms.provider", "mock")
                .withProperty("app.logistics.provider", "mock");

        var issues = ProductionSafetyVerifier.inspect(environment);

        assertTrue(issues.stream().anyMatch(value -> value.contains("演示种子")));
        assertTrue(issues.stream().anyMatch(value -> value.contains("JWT")));
        assertTrue(issues.stream().anyMatch(value -> value.contains("微信支付")));
        assertTrue(issues.stream().anyMatch(value -> value.contains("短信")));
        assertTrue(issues.stream().anyMatch(value -> value.contains("Prometheus")));
        assertEquals(19, issues.size());
    }

    @Test
    void acceptsStrongProductionConfiguration() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.seed.enabled", "false")
                .withProperty("app.jwt.secret", "a-secure-random-jwt-secret-with-48-bytes-value")
                .withProperty("app.security.secret-encryption-key",
                        "another-secure-random-secret-with-48-bytes-value")
                .withProperty("spring.datasource.password", "strong-database-password")
                .withProperty("app.cors.allowed-origins", "https://shop.example.com")
                .withProperty("app.storage.public-base-url", "https://cdn.example.com")
                .withProperty("app.wechat.mock", "false")
                .withProperty("app.wechat.real-payment-enabled", "true")
                .withProperty("app.sms.provider", "http")
                .withProperty("app.sms.http.endpoint", "https://sms.example.com/send")
                .withProperty("app.sms.http.token", "sms-token")
                .withProperty("app.logistics.provider", "kuaidi100")
                .withProperty("app.logistics.kuaidi100.customer", "customer")
                .withProperty("app.logistics.kuaidi100.key", "key")
                .withProperty("app.logistics.waybill.partner-id", "partner")
                .withProperty("app.logistics.waybill.partner-key", "partner-key")
                .withProperty("app.logistics.waybill.template-id", "template");

        assertTrue(ProductionSafetyVerifier.inspect(environment).isEmpty());
    }
}
