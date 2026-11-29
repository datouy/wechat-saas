package com.linlituan.saas.tenant;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.TenantAvailabilityChecker;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class TenantService implements TenantAvailabilityChecker {
    private final TenantRepository tenants;

    public TenantService(TenantRepository tenants) {
        this.tenants = tenants;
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
        requireById(tenantId);
    }
}
