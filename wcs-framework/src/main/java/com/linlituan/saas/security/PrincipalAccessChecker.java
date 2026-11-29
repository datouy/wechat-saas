package com.linlituan.saas.security;

public interface PrincipalAccessChecker {
    void requireActive(TenantContext.Context context);
}
