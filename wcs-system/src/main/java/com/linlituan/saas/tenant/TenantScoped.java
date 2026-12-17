package com.linlituan.saas.tenant;

/** Entity whose rows belong to exactly one tenant. */
public interface TenantScoped {
    Long getTenantId();
}
