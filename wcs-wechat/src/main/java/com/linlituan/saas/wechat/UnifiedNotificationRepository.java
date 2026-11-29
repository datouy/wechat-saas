package com.linlituan.saas.wechat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UnifiedNotificationRepository extends JpaRepository<UnifiedNotification, Long> {
    List<UnifiedNotification> findTop100ByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
    List<UnifiedNotification> findTop100ByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<UnifiedNotification> findByIdAndTenantIdAndMemberId(Long id, Long tenantId, Long memberId);
    long countByTenantIdAndMemberIdAndStatus(Long tenantId, Long memberId, String status);
}
