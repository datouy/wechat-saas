package com.linlituan.saas.inventory;

import com.linlituan.saas.tenant.Store;
import com.linlituan.saas.tenant.StoreRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantInventoryProvisioning {
    private final StoreRepository stores;
    private final WarehouseRepository warehouses;

    public TenantInventoryProvisioning(StoreRepository stores, WarehouseRepository warehouses) {
        this.stores = stores;
        this.warehouses = warehouses;
    }

    @Transactional
    public Warehouse requireDefault(Long tenantId) {
        Warehouse existing = warehouses.findFirstByTenantIdAndEnabledTrueOrderByIsDefaultDescIdAsc(tenantId)
                .orElse(null);
        if (existing != null) return existing;
        Store store = stores.findFirstByTenantIdAndEnabledTrueOrderByIsDefaultDescIdAsc(tenantId)
                .orElseGet(() -> {
                    Store created = new Store();
                    created.setTenantId(tenantId);
                    created.setCode("default");
                    created.setName("默认门店");
                    created.setEnabled(true);
                    created.setIsDefault(true);
                    return stores.saveAndFlush(created);
                });
        Warehouse created = new Warehouse();
        created.setTenantId(tenantId);
        created.setStoreId(store.getId());
        created.setCode("default");
        created.setName("默认仓库");
        created.setEnabled(true);
        created.setIsDefault(true);
        return warehouses.saveAndFlush(created);
    }
}
