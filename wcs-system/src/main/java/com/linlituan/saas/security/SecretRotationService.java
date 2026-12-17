package com.linlituan.saas.security;

import com.linlituan.saas.auth.UserAccount;
import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.tenant.TenantWechatConfig;
import com.linlituan.saas.tenant.TenantWechatConfigRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SecretRotationService {
    private final SecretCipherService cipher;
    private final UserAccountRepository users;
    private final TenantWechatConfigRepository wechatConfigs;

    public SecretRotationService(SecretCipherService cipher, UserAccountRepository users,
                                 TenantWechatConfigRepository wechatConfigs) {
        this.cipher = cipher;
        this.users = users;
        this.wechatConfigs = wechatConfigs;
    }

    @Transactional
    public RotationResult rotateAll() {
        long userCount = 0;
        for (UserAccount user : users.findAll()) {
            if (cipher.needsRewrap(user.getMfaSecretCipher())) {
                user.setMfaSecretCipher(cipher.rewrap(user.getMfaSecretCipher()));
                userCount++;
            }
        }
        long configCount = 0;
        for (TenantWechatConfig config : wechatConfigs.findAll()) {
            boolean changed = false;
            if (cipher.needsRewrap(config.getAppSecretCipher())) {
                config.setAppSecretCipher(cipher.rewrap(config.getAppSecretCipher())); changed = true;
            }
            if (cipher.needsRewrap(config.getApiV3KeyCipher())) {
                config.setApiV3KeyCipher(cipher.rewrap(config.getApiV3KeyCipher())); changed = true;
            }
            if (cipher.needsRewrap(config.getPrivateKeyCipher())) {
                config.setPrivateKeyCipher(cipher.rewrap(config.getPrivateKeyCipher())); changed = true;
            }
            if (cipher.needsRewrap(config.getPublicKeyCipher())) {
                config.setPublicKeyCipher(cipher.rewrap(config.getPublicKeyCipher())); changed = true;
            }
            if (changed) configCount++;
        }
        return new RotationResult(cipher.activeKeyId(), userCount, configCount);
    }

    public record RotationResult(String activeKeyId, long reencryptedUsers, long reencryptedWechatConfigs) { }
}
