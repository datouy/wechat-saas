package com.linlituan.saas.inventory;

import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.content.AssetRepository;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.tenant.StoreRepository;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class TenantQuotaService {
    private final TenantRepository tenants;
    private final MemberRepository members;
    private final ProductRepository products;
    private final UserAccountRepository users;
    private final StoreRepository stores;
    private final AssetRepository assets;

    public TenantQuotaService(TenantRepository tenants, MemberRepository members,
                              ProductRepository products, UserAccountRepository users,
                              StoreRepository stores, AssetRepository assets) {
        this.tenants = tenants;
        this.members = members;
        this.products = products;
        this.users = users;
        this.stores = stores;
        this.assets = assets;
    }

    public void assertMember(Long tenantId) {
        Tenant tenant = tenantForUpdate(tenantId);
        if (members.countByTenantId(tenantId) >= tenant.getMaxMembers()) limit("会员");
    }

    public void assertProduct(Long tenantId) {
        Tenant tenant = tenantForUpdate(tenantId);
        if (products.countByTenantId(tenantId) >= tenant.getMaxProducts()) limit("商品");
    }

    public void assertStaff(Long tenantId) {
        Tenant tenant = tenantForUpdate(tenantId);
        if (users.countByTenantIdAndRoleIn(tenantId, java.util.Set.of("OWNER", "MANAGER", "FULFILLMENT"))
                >= tenant.getMaxStaff()) limit("员工");
    }

    public void assertStore(Long tenantId) {
        Tenant tenant = tenantForUpdate(tenantId);
        if (stores.countByTenantId(tenantId) >= tenant.getMaxStores()) limit("门店");
    }

    public void assertStorage(Long tenantId, long additionalBytes) {
        Tenant tenant = tenantForUpdate(tenantId);
        long max = tenant.getMaxStorageMb() * 1024L * 1024L;
        if (assets.sumSizeBytesByTenantId(tenantId) + additionalBytes > max) {
            throw new ApiException(HttpStatus.CONFLICT, "TENANT_STORAGE_QUOTA", "租户素材空间已用完");
        }
    }

    public UsageView usage(Long tenantId) {
        Tenant tenant = tenant(tenantId);
        return new UsageView(tenant.getPlanCode(), tenant.getMaxMembers(), members.countByTenantId(tenantId),
                tenant.getMaxProducts(), products.countByTenantId(tenantId),
                tenant.getMaxStaff(), Math.toIntExact(users.countByTenantIdAndRoleIn(tenantId,
                        java.util.Set.of("OWNER", "MANAGER", "FULFILLMENT"))),
                tenant.getMaxStores(), stores.countByTenantId(tenantId),
                tenant.getMaxStorageMb(), assets.sumSizeBytesByTenantId(tenantId) / 1024 / 1024);
    }

    private Tenant tenant(Long tenantId) {
        return tenants.findById(tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "租户不存在"));
    }

    /**
     * Quota checks and the corresponding insert must stay inside one transaction. Locking the
     * tenant row serializes all quota-consuming writes for that tenant and also protects plan
     * updates from racing with a check.
     */
    private Tenant tenantForUpdate(Long tenantId) {
        return tenants.findByIdForUpdate(tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "租户不存在"));
    }

    private void limit(String resource) {
        throw new ApiException(HttpStatus.CONFLICT, "TENANT_QUOTA", resource + "数量已达到当前套餐上限");
    }

    public record UsageView(String planCode, Integer maxMembers, Long memberCount,
                            Integer maxProducts, Long productCount, Integer maxStaff, Integer staffCount,
                            Integer maxStores, Long storeCount, Integer maxStorageMb, Long storageUsedMb) {
    }
}
