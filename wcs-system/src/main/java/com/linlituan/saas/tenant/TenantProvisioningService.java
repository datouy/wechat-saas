package com.linlituan.saas.tenant;

import com.linlituan.saas.auth.UserAccount;
import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class TenantProvisioningService {
    private final TenantRepository tenants;
    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;

    public TenantProvisioningService(TenantRepository tenants, UserAccountRepository users,
                                     PasswordEncoder passwordEncoder) {
        this.tenants = tenants;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Tenant provision(CreateTenantRequest request) {
        String code = request.code().trim();
        if (tenants.findByCode(code).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "TENANT_EXISTS", "租户标识已存在");
        }
        Tenant tenant = new Tenant();
        tenant.setCode(code);
        tenant.setName(request.name().trim());
        tenant.setStatus("ACTIVE");
        tenant.setExpiresAt(request.expiresAt());
        tenants.save(tenant);

        UserAccount owner = new UserAccount();
        owner.setTenantId(tenant.getId());
        owner.setUsername(request.ownerUsername().trim());
        owner.setDisplayName(request.ownerDisplayName().trim());
        owner.setRole("OWNER");
        owner.setStatus("ACTIVE");
        owner.setPasswordHash(passwordEncoder.encode(request.ownerPassword()));
        users.save(owner);
        return tenant;
    }

    @Transactional
    public Tenant updateLifecycle(Long id, String status, Instant expiresAt) {
        Tenant tenant = tenants.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "租户不存在"));
        if (!java.util.Set.of("ACTIVE", "SUSPENDED", "CLOSED").contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TENANT_STATUS", "租户状态无效");
        }
        tenant.setStatus(status);
        tenant.setExpiresAt(expiresAt);
        return tenants.save(tenant);
    }

    public record CreateTenantRequest(String code, String name, String ownerUsername,
                                      String ownerPassword, String ownerDisplayName,
                                      Instant expiresAt) {
    }

    public record LifecycleRequest(String status, Instant expiresAt) {
    }

    public record TenantAdminView(Long id, String code, String name, String status, Instant expiresAt,
                                  Instant createdAt) {
        public static TenantAdminView from(Tenant tenant) {
            return new TenantAdminView(tenant.getId(), tenant.getCode(), tenant.getName(), tenant.getStatus(),
                    tenant.getExpiresAt(), tenant.getCreatedAt());
        }
    }
}
