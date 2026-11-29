package com.linlituan.saas.security;

public interface TenantAvailabilityChecker {
    void requireUsable(Long tenantId);
}
