package com.linlituan.saas.tenant;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;

public interface TenantSubscriptionRepository extends JpaRepository<TenantSubscription, Long> {
    Optional<TenantSubscription> findByTenantId(Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TenantSubscription s where s.tenantId = :tenantId")
    Optional<TenantSubscription> findByTenantIdForUpdate(@Param("tenantId") Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TenantSubscription s where s.id = :id")
    Optional<TenantSubscription> findByIdForUpdate(@Param("id") Long id);

    @Query("select s from TenantSubscription s where " +
            "(s.status in ('TRIAL','ACTIVE') and s.currentPeriodEnd <= :now) or " +
            "(s.status = 'GRACE' and s.graceEndsAt <= :now) order by s.currentPeriodEnd")
    List<TenantSubscription> findDue(@Param("now") Instant now, Pageable pageable);
}
