package com.linlituan.saas.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WarehouseStockRepository extends JpaRepository<WarehouseStock, Long> {
    List<WarehouseStock> findByTenantIdAndWarehouseIdOrderBySkuIdAsc(Long tenantId, Long warehouseId);
    Optional<WarehouseStock> findByTenantIdAndWarehouseIdAndSkuId(Long tenantId, Long warehouseId, Long skuId);
    List<WarehouseStock> findByTenantIdAndSkuId(Long tenantId, Long skuId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from WarehouseStock s where s.tenantId = :tenantId "
            + "and s.warehouseId = :warehouseId and s.skuId = :skuId")
    Optional<WarehouseStock> findForUpdate(@Param("tenantId") Long tenantId,
                                           @Param("warehouseId") Long warehouseId,
                                           @Param("skuId") Long skuId);
}
