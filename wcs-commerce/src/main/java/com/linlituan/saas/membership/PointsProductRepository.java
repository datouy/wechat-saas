package com.linlituan.saas.membership;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface PointsProductRepository extends JpaRepository<PointsProduct, Long> {
    List<PointsProduct> findByTenantIdOrderByPointsCostAsc(Long tenantId);
    List<PointsProduct> findByTenantIdAndEnabledTrueOrderByPointsCostAsc(Long tenantId);
    Optional<PointsProduct> findByIdAndTenantId(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PointsProduct p where p.id = :id and p.tenantId = :tenantId")
    Optional<PointsProduct> findForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
}
