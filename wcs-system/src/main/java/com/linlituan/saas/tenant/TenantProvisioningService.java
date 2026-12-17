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
    private final StoreRepository stores;
    private final com.linlituan.saas.security.AccessStateCache accessCache;
    private final ServicePlanService plans;
    private final TenantSubscriptionService subscriptions;
    private final TenantSubscriptionRepository subscriptionRows;

    public TenantProvisioningService(TenantRepository tenants, UserAccountRepository users,
                                     PasswordEncoder passwordEncoder, StoreRepository stores,
                                     com.linlituan.saas.security.AccessStateCache accessCache,
                                     ServicePlanService plans, TenantSubscriptionService subscriptions,
                                     TenantSubscriptionRepository subscriptionRows) {
        this.tenants = tenants;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.stores = stores;
        this.accessCache = accessCache;
        this.plans = plans;
        this.subscriptions = subscriptions;
        this.subscriptionRows = subscriptionRows;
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
        ServicePlan plan = plans.requireActive(request.planCode() == null || request.planCode().isBlank()
                ? "STANDARD" : request.planCode());
        tenant.setPlanCode(plan.getCode());
        tenant.setMaxMembers(plan.getMaxMembers());
        tenant.setMaxProducts(plan.getMaxProducts());
        tenant.setMaxStaff(plan.getMaxStaff());
        tenant.setMaxStores(plan.getMaxStores());
        tenant.setMaxStorageMb(plan.getMaxStorageMb());
        tenants.save(tenant);

        UserAccount owner = new UserAccount();
        owner.setTenantId(tenant.getId());
        owner.setUsername(request.ownerUsername().trim());
        owner.setDisplayName(request.ownerDisplayName().trim());
        owner.setRole("OWNER");
        owner.setStatus("ACTIVE");
        owner.setPasswordHash(passwordEncoder.encode(request.ownerPassword()));
        users.save(owner);
        Store store = new Store();
        store.setTenantId(tenant.getId());
        store.setCode("default");
        store.setName(tenant.getName() + "默认门店");
        store.setEnabled(true);
        store.setIsDefault(true);
        stores.save(store);
        subscriptions.initialize(tenant, plan.getCode(), request.expiresAt());
        return tenant;
    }

    @Transactional
    public Tenant updateLifecycle(Long id, String status, Instant expiresAt) {
        Tenant tenant = tenants.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "租户不存在"));
        if (!java.util.Set.of("ACTIVE", "SUSPENDED", "CLOSED").contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TENANT_STATUS", "租户状态无效");
        }
        tenant.setStatus(status);
        tenant.setExpiresAt(expiresAt);
        accessCache.evictTenant(id);
        return tenants.save(tenant);
    }

    @Transactional
    public Tenant updatePlan(Long id, PlanRequest request) {
        Tenant tenant = tenants.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "租户不存在"));
        if (request == null || request.planCode() == null || request.planCode().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PLAN_INVALID", "套餐信息不完整");
        }
        tenant.setPlanCode(request.planCode().trim().toUpperCase());
        tenant.setMaxMembers(positive(request.maxMembers(), tenant.getMaxMembers()));
        tenant.setMaxProducts(positive(request.maxProducts(), tenant.getMaxProducts()));
        tenant.setMaxStaff(positive(request.maxStaff(), tenant.getMaxStaff()));
        tenant.setMaxStores(positive(request.maxStores(), tenant.getMaxStores()));
        tenant.setMaxStorageMb(positive(request.maxStorageMb(), tenant.getMaxStorageMb()));
        Tenant saved = tenants.save(tenant);
        subscriptionRows.findByTenantId(id).ifPresent(subscription -> {
            subscription.setPlanCode(saved.getPlanCode());
            subscriptionRows.save(subscription);
        });
        accessCache.evictTenant(id);
        return saved;
    }

    private int positive(Integer value, Integer fallback) {
        return value == null ? fallback : Math.max(1, value);
    }

    public record CreateTenantRequest(String code, String name, String ownerUsername,
                                      String ownerPassword, String ownerDisplayName,
                                      Instant expiresAt, String planCode) {
    }

    public record LifecycleRequest(String status, Instant expiresAt) {
    }

    public record PlanRequest(String planCode, Integer maxMembers, Integer maxProducts,
                              Integer maxStaff, Integer maxStores, Integer maxStorageMb) {
    }

    public record TenantAdminView(Long id, String code, String name, String status, Instant expiresAt,
                                  String planCode, Integer maxMembers, Integer maxProducts,
                                  Integer maxStaff, Integer maxStores, Integer maxStorageMb,
                                  Instant createdAt) {
        public static TenantAdminView from(Tenant tenant) {
            return new TenantAdminView(tenant.getId(), tenant.getCode(), tenant.getName(), tenant.getStatus(),
                    tenant.getExpiresAt(), tenant.getPlanCode(), tenant.getMaxMembers(), tenant.getMaxProducts(),
                    tenant.getMaxStaff(), tenant.getMaxStores(), tenant.getMaxStorageMb(), tenant.getCreatedAt());
        }
    }
}
