package com.linlituan.saas.wechat;

import com.linlituan.saas.security.SecretCipherService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.tenant.TenantWechatConfig;
import com.linlituan.saas.tenant.TenantWechatConfigRepository;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TenantWechatConfigService {
    private final TenantWechatConfigRepository configs;
    private final SecretCipherService cipher;
    private final Environment environment;

    public TenantWechatConfigService(TenantWechatConfigRepository configs, SecretCipherService cipher,
                                     Environment environment) {
        this.configs = configs;
        this.cipher = cipher;
        this.environment = environment;
    }

    @Transactional
    public TenantWechatConfig getOrCreate(Long tenantId) {
        return configs.findByTenantId(tenantId).orElseGet(() -> {
            TenantWechatConfig config = new TenantWechatConfig();
            config.setTenantId(tenantId);
            config.setMock(environment.getProperty("app.wechat.mock", Boolean.class, true));
            config.setPaymentEnabled(false);
            config.setSubscribeTemplatesJson(environment.getProperty("app.wechat.subscribe-templates", "{}"));
            return configs.save(config);
        });
    }

    public RuntimeConfig runtime(Long tenantId) {
        TenantWechatConfig config = getOrCreate(tenantId);
        return runtime(config);
    }

    public List<RuntimeConfig> runtimeCandidatesByPublicKeyId(String publicKeyId) {
        if (publicKeyId == null || publicKeyId.isBlank()) return List.of();
        return configs.findByPublicKeyId(publicKeyId.trim()).stream().map(this::runtime).toList();
    }

    private RuntimeConfig runtime(TenantWechatConfig config) {
        return new RuntimeConfig(config.getTenantId(), config.getAppId(), cipher.decrypt(config.getAppSecretCipher()),
                config.getMchId(), cipher.decrypt(config.getApiV3KeyCipher()),
                cipher.decrypt(config.getPrivateKeyCipher()), config.getSerialNo(),
                cipher.decrypt(config.getPublicKeyCipher()), config.getPublicKeyId(), config.getNotifyUrl(),
                config.getSubscribeTemplatesJson() == null ? "{}" : config.getSubscribeTemplatesJson(),
                Boolean.TRUE.equals(config.getMock()), Boolean.TRUE.equals(config.getPaymentEnabled()));
    }

    @Transactional
    public AdminView update(Long tenantId, UpdateRequest request) {
        TenantWechatConfig config = getOrCreate(tenantId);
        if (request.appId() != null) {
            String appId = optionalTrim(request.appId(), 64);
            if (appId != null) {
                configs.findFirstByAppIdOrderByTenantIdAsc(appId)
                        .filter(existing -> !existing.getId().equals(config.getId()))
                        .ifPresent(existing -> {
                            throw new ApiException(HttpStatus.CONFLICT, "WECHAT_APP_ID_EXISTS",
                                    "该微信 AppID 已绑定其他租户");
                        });
            }
            config.setAppId(appId);
        }
        if (request.appSecret() != null) config.setAppSecretCipher(cipher.encrypt(trim(request.appSecret(), 1024)));
        if (request.mchId() != null) {
            String mchId = optionalTrim(request.mchId(), 64);
            if (mchId != null) {
                configs.findByMchId(mchId)
                        .filter(existing -> !existing.getId().equals(config.getId()))
                        .ifPresent(existing -> {
                            throw new ApiException(HttpStatus.CONFLICT, "WECHAT_MCH_EXISTS",
                                    "该微信支付商户号已绑定其他租户");
                        });
            }
            config.setMchId(mchId);
        }
        if (request.apiV3Key() != null) config.setApiV3KeyCipher(cipher.encrypt(trim(request.apiV3Key(), 1024)));
        if (request.privateKey() != null) config.setPrivateKeyCipher(cipher.encrypt(request.privateKey()));
        if (request.serialNo() != null) config.setSerialNo(trim(request.serialNo(), 128));
        if (request.publicKey() != null) config.setPublicKeyCipher(cipher.encrypt(request.publicKey()));
        if (request.publicKeyId() != null) config.setPublicKeyId(trim(request.publicKeyId(), 128));
        if (request.notifyUrl() != null) config.setNotifyUrl(trim(request.notifyUrl(), 300));
        if (request.subscribeTemplatesJson() != null) config.setSubscribeTemplatesJson(request.subscribeTemplatesJson());
        if (request.mock() != null) config.setMock(request.mock());
        if (request.paymentEnabled() != null) config.setPaymentEnabled(request.paymentEnabled());
        return AdminView.from(configs.save(config));
    }

    public AdminView view(Long tenantId) {
        return AdminView.from(getOrCreate(tenantId));
    }

    private String trim(String value, int max) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }

    private String optionalTrim(String value, int max) {
        String trimmed = trim(value, max);
        return trimmed == null || trimmed.isBlank() ? null : trimmed;
    }

    public record RuntimeConfig(Long tenantId, String appId, String appSecret, String mchId, String apiV3Key,
                                String privateKey, String serialNo, String publicKey, String publicKeyId,
                                String notifyUrl, String subscribeTemplatesJson, boolean mock, boolean paymentEnabled) {
    }

    public record UpdateRequest(String appId, String appSecret, String mchId, String apiV3Key,
                                String privateKey, String serialNo, String publicKey, String publicKeyId,
                                String notifyUrl, String subscribeTemplatesJson, Boolean mock,
                                Boolean paymentEnabled) {
    }

    public record AdminView(String appId, boolean hasAppSecret, String mchId, boolean hasApiV3Key,
                            String serialNo, boolean hasPrivateKey, String publicKeyId, boolean hasPublicKey,
                            String notifyUrl, String subscribeTemplatesJson, boolean mock, boolean paymentEnabled) {
        public static AdminView from(TenantWechatConfig config) {
            return new AdminView(config.getAppId(), notBlank(config.getAppSecretCipher()), config.getMchId(),
                    notBlank(config.getApiV3KeyCipher()), config.getSerialNo(), notBlank(config.getPrivateKeyCipher()),
                    config.getPublicKeyId(), notBlank(config.getPublicKeyCipher()), config.getNotifyUrl(),
                    config.getSubscribeTemplatesJson(), Boolean.TRUE.equals(config.getMock()),
                    Boolean.TRUE.equals(config.getPaymentEnabled()));
        }

        private static boolean notBlank(String value) {
            return value != null && !value.isBlank();
        }
    }
}
