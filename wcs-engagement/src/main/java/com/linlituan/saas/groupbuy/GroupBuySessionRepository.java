package com.linlituan.saas.groupbuy;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface GroupBuySessionRepository extends JpaRepository<GroupBuySession, Long> {
    List<GroupBuySession> findByTenantIdAndActivityIdOrderByCreatedAtDesc(Long tenantId, Long activityId);
    Optional<GroupBuySession> findByTenantIdAndId(Long tenantId, Long id);
    Optional<GroupBuySession> findByTenantIdAndInviteCode(Long tenantId, String inviteCode);
    List<GroupBuySession> findTop100ByStatusAndEndAtBeforeOrderByEndAtAsc(String status, Instant endAt);
    long countByTenantIdAndActivityIdAndStatus(Long tenantId, Long activityId, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from GroupBuySession s where s.tenantId = :tenantId and s.id = :id")
    Optional<GroupBuySession> findForUpdate(@Param("tenantId") Long tenantId, @Param("id") Long id);
}
