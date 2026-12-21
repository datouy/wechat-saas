package com.linlituan.saas.community;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PickupPointRepository extends JpaRepository<PickupPoint, Long> {
    List<PickupPoint> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<PickupPoint> findByTenantIdAndEnabledTrueOrderByCreatedAtDesc(Long tenantId);
    Optional<PickupPoint> findByIdAndTenantId(Long id, Long tenantId);
    long countByTenantIdAndEnabledTrue(Long tenantId);
    Optional<PickupPoint> findByIdAndTenantIdAndEnabledTrue(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PickupPoint p where p.id = :id and p.tenantId = :tenantId")
    Optional<PickupPoint> findByIdAndTenantIdForUpdate(@Param("id") Long id,
                                                       @Param("tenantId") Long tenantId);
}
