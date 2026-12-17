package com.linlituan.saas.tenant;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.TenantAvailabilityChecker;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class TenantService implements TenantAvailabilityChecker {
    private final TenantRepository tenants;
    private final com.linlituan.saas.security.AccessStateCache cache;

    public TenantService(TenantRepository tenants, com.linlituan.saas.security.AccessStateCache cache) {
        this.tenants = tenants;
        this.cache = cache;
    }

    public Tenant requireByCode(String code) {
        Tenant tenant = tenants.findByCode(code)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "租户不存在"));
        requireUsable(tenant);
        return tenant;
    }

    public Tenant requireById(Long id) {
        Tenant tenant = tenants.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "租户不存在"));
        requireUsable(tenant);
        return tenant;
    }

    public void requireUsable(Tenant tenant) {
        if (!"ACTIVE".equals(tenant.getStatus())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_DISABLED", "租户已停用");
        }
        if (tenant.getExpiresAt() != null && !tenant.getExpiresAt().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_EXPIRED", "租户服务已到期");
        }
    }

    @Override
    public void requireUsable(Long tenantId) {
        if (!cache.get("tenant:" + tenantId, () -> {
            try { requireById(tenantId); return true; } catch (ApiException ex) { return false; }
        })) throw new ApiException(HttpStatus.FORBIDDEN, "TENANT_DISABLED", "租户已停用或已到期");
    }
}
