package com.linlituan.saas.product;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InventoryAdjustmentRepository extends JpaRepository<InventoryAdjustment, Long> {
    List<InventoryAdjustment> findTop50ByTenantIdAndProductIdOrderByCreatedAtDesc(Long tenantId, Long productId);
    Optional<InventoryAdjustment> findByIdAndTenantId(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from InventoryAdjustment a where a.id = :id and a.tenantId = :tenantId")
    Optional<InventoryAdjustment> findByIdAndTenantIdForUpdate(@Param("id") Long id,
                                                               @Param("tenantId") Long tenantId);
}

