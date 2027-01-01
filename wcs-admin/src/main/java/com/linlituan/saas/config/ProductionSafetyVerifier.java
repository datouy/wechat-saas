package com.linlituan.saas.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
@Profile("prod")
public class ProductionSafetyVerifier implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ProductionSafetyVerifier.class);
    private final Environment environment;

    public ProductionSafetyVerifier(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> issues = inspect(environment);
        boolean strict = environment.getProperty("app.production.strict", Boolean.class, true);
        if (issues.isEmpty()) {
            log.info("Production safety checks passed");
            return;
        }
        if (strict) {
            throw new IllegalStateException("生产安全门禁未通过: " + String.join("；", issues));
        }
        issues.forEach(issue -> log.warn("Production safety warning: {}", issue));
    }

    public static List<String> inspect(Environment environment) {
        List<String> issues = new ArrayList<>();
        if (environment.getProperty("app.seed.enabled", Boolean.class, false)) {
            issues.add("生产环境禁止启用演示种子账号");
        }
        requireSecret(environment, "app.jwt.secret", "JWT 密钥", issues);
        requireSecret(environment, "app.security.secret-encryption-key", "配置加密密钥", issues);
        String metricsToken = environment.getProperty("app.observability.metrics-token", "");
        if (!metricsToken.isBlank() && metricsToken.trim().length() < 24) {
            issues.add("Prometheus 抓取令牌至少需要 24 位随机字符");
        }
        String bootstrapPassword = environment.getProperty("app.bootstrap.platform-password", "");
        if (!bootstrapPassword.isBlank() && (bootstrapPassword.length() < 12
                || bootstrapPassword.toLowerCase(Locale.ROOT).contains("replace")
                || bootstrapPassword.toLowerCase(Locale.ROOT).contains("change"))) {
            issues.add("平台管理员首启密码不能使用示例值，且长度至少为 12 位");
        }
        String databasePassword = environment.getProperty("spring.datasource.password", "");
        if (databasePassword.length() < 12 || "123456".equals(databasePassword)) {
            issues.add("数据库密码必须设置为至少 12 位的高强度值");
        }
        String redisPassword = environment.getProperty("spring.data.redis.password", "");
        if (redisPassword.length() < 16 || redisPassword.toLowerCase(Locale.ROOT).contains("replace")) {
            issues.add("Redis 必须设置至少 16 位独立口令");
        }
        String cors = environment.getProperty("app.cors.allowed-origins", "");
        if (cors.isBlank() || cors.contains("*")) {
            issues.add("CORS 必须配置明确来源，禁止通配符");
        }
        String publicUrl = environment.getProperty("app.storage.public-base-url", "");
        if (!publicUrl.toLowerCase(Locale.ROOT).startsWith("https://")) {
            issues.add("对象存储公开地址必须是 HTTPS 公网域名");
        }
        if (environment.getProperty("app.wechat.mock", Boolean.class, true)) {
            issues.add("生产环境禁止使用 Mock 微信登录");
        }
        if (!environment.getProperty("app.wechat.real-payment-enabled", Boolean.class, false)) {
            issues.add("真实微信支付尚未启用");
        }
        requireRealProvider(environment, "app.sms.provider", "短信", issues);
        requireRealProvider(environment, "app.logistics.provider", "物流/电子面单", issues);
        requireValue(environment, "app.sms.http.endpoint", "短信网关地址", issues);
        requireValue(environment, "app.sms.http.token", "短信网关令牌", issues);
        requireValue(environment, "app.logistics.kuaidi100.customer", "快递查询客户号", issues);
        requireValue(environment, "app.logistics.kuaidi100.key", "快递查询密钥", issues);
        requireValue(environment, "app.logistics.waybill.partner-id", "电子面单合作方 ID", issues);
        requireValue(environment, "app.logistics.waybill.partner-key", "电子面单密钥", issues);
        requireValue(environment, "app.logistics.waybill.template-id", "电子面单模板 ID", issues);
        return List.copyOf(issues);
    }

    private static void requireSecret(Environment environment, String property, String label,
                                      List<String> issues) {
        String value = environment.getProperty(property, "");
        String lower = value.toLowerCase(Locale.ROOT);
        if (value.length() < 32 || lower.contains("change") || lower.contains("dev-only")
                || lower.contains("test-") || lower.contains("replace")) {
            issues.add(label + "必须是独立的至少 32 位随机值");
        }
    }

    private static void requireRealProvider(Environment environment, String property, String label,
                                            List<String> issues) {
        String provider = environment.getProperty(property, "").toLowerCase(Locale.ROOT);
        if (provider.isBlank() || "mock".equals(provider)) {
            issues.add(label + "必须配置真实服务商");
        }
    }

    private static void requireValue(Environment environment, String property, String label,
                                     List<String> issues) {
        if (environment.getProperty(property, "").isBlank()) {
            issues.add(label + "尚未配置");
        }
    }
}
