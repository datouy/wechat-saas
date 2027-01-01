package com.linlituan.saas.community;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface LeaderRepository extends JpaRepository<Leader, Long> {
    List<Leader> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<Leader> findByIdAndTenantId(Long id, Long tenantId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Leader l where l.id = :id and l.tenantId = :tenantId")
    Optional<Leader> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
    Optional<Leader> findByTenantIdAndPickupPointIdAndStatus(Long tenantId, Long pickupPointId, String status);
    boolean existsByTenantIdAndPickupPointIdAndStatus(Long tenantId, Long pickupPointId, String status);
    boolean existsByTenantIdAndPickupPointIdAndStatusAndIdNot(Long tenantId, Long pickupPointId,
                                                              String status, Long id);
}
