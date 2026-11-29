package com.linlituan.saas.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface ProductBehaviorEventRepository extends JpaRepository<ProductBehaviorEvent, Long> {
    List<ProductBehaviorEvent> findTop20ByTenantIdAndMemberIdAndCreatedAtAfterOrderByCreatedAtDesc(
            Long tenantId, Long memberId, Instant createdAt);
    long countByTenantIdAndEventTypeAndCreatedAtAfter(Long tenantId, String eventType, Instant createdAt);
}
