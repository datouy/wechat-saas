package com.linlituan.saas.security;

import com.linlituan.saas.auth.UserAccount;
import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.auth.RefreshSessionRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class UserAccessTokenStateChecker implements AccessTokenStateChecker {
    private final UserAccountRepository users;
    private final RefreshSessionRepository sessions;
    private final AccessStateCache cache;

    public UserAccessTokenStateChecker(UserAccountRepository users, RefreshSessionRepository sessions,
                                       AccessStateCache cache) {
        this.users = users;
        this.sessions = sessions;
        this.cache = cache;
    }

    @Override
    public boolean isCurrent(Long userId, Long tenantId, long tokenVersion) {
        long current = cache.getLong("auth-version:" + tenantId + ":" + userId, () -> users
                .findByIdAndTenantId(userId, tenantId)
                .filter(user -> "ACTIVE".equals(user.getStatus()))
                .map(UserAccount::getTokenVersion)
                .orElse(-1L));
        if (current < 0 || current != tokenVersion) return false;
        return true;
    }

    @Override
    public boolean isCurrent(Long userId, Long tenantId, long tokenVersion, Long sessionId) {
        if (!isCurrent(userId, tenantId, tokenVersion)) return false;
        if (sessionId == null) return true;
        return cache.get("session:" + tenantId + ":" + sessionId, () -> sessions
                .findByIdAndTenantIdAndPrincipalTypeAndPrincipalIdAndRevokedAtIsNullAndExpiresAtAfter(
                        sessionId, tenantId, "ADMIN", userId, Instant.now())
                .isPresent());
    }
}
