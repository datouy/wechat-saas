package com.linlituan.saas.security;

import com.linlituan.saas.auth.UserAccount;
import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.tenant.TenantWechatConfig;
import com.linlituan.saas.tenant.TenantWechatConfigRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

@Service
public class SecretRotationService {
    private static final Map<String, List<String>> SENSITIVE_COLUMNS = Map.of(
            "saas_members", List.of("phone"),
            "saas_member_addresses", List.of("receiver_name", "phone", "detail"),
            "saas_orders", List.of("receiver_name", "receiver_phone", "delivery_address", "remark"),
            "saas_leader_withdrawals", List.of("account_name", "account_no", "bank_name"),
            "saas_after_sales", List.of("reason", "handle_note")
    );
    private final SecretCipherService cipher;
    private final UserAccountRepository users;
    private final TenantWechatConfigRepository wechatConfigs;
    private final JdbcTemplate jdbc;

    public SecretRotationService(SecretCipherService cipher, UserAccountRepository users,
                                 TenantWechatConfigRepository wechatConfigs, JdbcTemplate jdbc) {
        this.cipher = cipher;
        this.users = users;
        this.wechatConfigs = wechatConfigs;
        this.jdbc = jdbc;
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
        long sensitiveCount = 0;
        String activePrefix = "pii:v1:" + cipher.activeKeyId() + ":";
        for (Map.Entry<String, List<String>> table : SENSITIVE_COLUMNS.entrySet()) {
            for (String column : table.getValue()) {
                String select = "select id, " + column + " as field_value from " + table.getKey()
                        + " where " + column + " like 'pii:v1:%' and " + column + " not like ?";
                for (Map<String, Object> row : jdbc.queryForList(select, activePrefix + "%")) {
                    Object value = row.get("field_value");
                    if (!(value instanceof String ciphertext)) continue;
                    sensitiveCount += jdbc.update("update " + table.getKey() + " set " + column + " = ? where id = ?",
                            cipher.encryptSensitive(cipher.decryptSensitive(ciphertext)), row.get("id"));
                }
            }
        }
        return new RotationResult(cipher.activeKeyId(), userCount, configCount, sensitiveCount);
    }

    public record RotationResult(String activeKeyId, long reencryptedUsers, long reencryptedWechatConfigs,
                                 long reencryptedSensitiveFields) { }
}
