package com.linlituan.saas.promotion;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MarketingActivityRepository extends JpaRepository<MarketingActivity, Long> {
    java.util.List<MarketingActivity> findTop100ByActivityTypeAndEnabledTrue(String activityType);
    List<MarketingActivity> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<MarketingActivity> findByTenantIdAndEnabledTrueAndStartAtBeforeAndEndAtAfterOrderByEndAtAsc(
            Long tenantId, Instant start, Instant end);
    Optional<MarketingActivity> findByIdAndTenantId(Long id, Long tenantId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MarketingActivity> findByIdAndTenantIdAndEnabledTrue(Long id, Long tenantId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from MarketingActivity a where a.id = :id and a.tenantId = :tenantId")
    Optional<MarketingActivity> findByIdAndTenantIdForUpdate(@org.springframework.data.repository.query.Param("id") Long id,
                                                             @org.springframework.data.repository.query.Param("tenantId") Long tenantId);
}
