package com.linlituan.saas.inventory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {
    List<Warehouse> findByTenantIdOrderByIsDefaultDescCreatedAtAsc(Long tenantId);
    List<Warehouse> findByTenantIdAndStoreIdOrderByIsDefaultDescCreatedAtAsc(Long tenantId, Long storeId);
    Optional<Warehouse> findByIdAndTenantId(Long id, Long tenantId);
    Optional<Warehouse> findFirstByTenantIdAndStoreIdAndEnabledTrueOrderByIsDefaultDescIdAsc(
            Long tenantId, Long storeId);
    Optional<Warehouse> findFirstByTenantIdAndEnabledTrueOrderByIsDefaultDescIdAsc(Long tenantId);
    long countByTenantId(Long tenantId);
}
