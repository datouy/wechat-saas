package com.linlituan.saas.wechat;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UnifiedNotificationRepository extends JpaRepository<UnifiedNotification, Long> {
    List<UnifiedNotification> findTop100ByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
    List<UnifiedNotification> findTop100ByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<UnifiedNotification> findByIdAndTenantIdAndMemberId(Long id, Long tenantId, Long memberId);
    long countByTenantIdAndMemberIdAndStatus(Long tenantId, Long memberId, String status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update UnifiedNotification n set n.status = 'READ', n.readAt = :readAt "
            + "where n.tenantId = :tenantId and n.memberId = :memberId and n.status = 'UNREAD'")
    int markAllRead(@Param("tenantId") Long tenantId, @Param("memberId") Long memberId,
                    @Param("readAt") Instant readAt);
}
