package com.linlituan.saas.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface InventoryLedgerRepository extends JpaRepository<InventoryLedger, Long> {
    List<InventoryLedger> findTop100ByTenantIdAndSkuIdOrderByIdDesc(Long tenantId, Long skuId);
}
