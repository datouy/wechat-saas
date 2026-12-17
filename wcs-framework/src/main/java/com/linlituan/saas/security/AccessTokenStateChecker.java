package com.linlituan.saas.security;

public interface AccessTokenStateChecker {
    boolean isCurrent(Long userId, Long tenantId, long tokenVersion);
}
