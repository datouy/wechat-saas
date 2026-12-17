package com.linlituan.saas.security;

import com.linlituan.saas.auth.UserAccount;
import com.linlituan.saas.auth.UserAccountRepository;
import org.springframework.stereotype.Component;

@Component
public class UserAccessTokenStateChecker implements AccessTokenStateChecker {
    private final UserAccountRepository users;
    private final AccessStateCache cache;

    public UserAccessTokenStateChecker(UserAccountRepository users, AccessStateCache cache) {
        this.users = users;
        this.cache = cache;
    }

    @Override
    public boolean isCurrent(Long userId, Long tenantId, long tokenVersion) {
        long current = cache.getLong("auth-version:" + tenantId + ":" + userId, () -> users
                .findByIdAndTenantId(userId, tenantId)
                .filter(user -> "ACTIVE".equals(user.getStatus()))
                .map(UserAccount::getTokenVersion)
                .orElse(-1L));
        return current >= 0 && current == tokenVersion;
    }
}
