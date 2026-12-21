package com.linlituan.saas.security;

public interface AccessTokenStateChecker {
    boolean isCurrent(Long userId, Long tenantId, long tokenVersion);

    /**
     * Access tokens issued by the login flow carry the refresh-session id as
     * {@code sid}. Older tokens without a session claim keep the compatibility
     * behavior supplied by the implementation.
     */
    default boolean isCurrent(Long userId, Long tenantId, long tokenVersion, Long sessionId) {
        return isCurrent(userId, tenantId, tokenVersion);
    }
}
