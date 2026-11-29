package com.linlituan.saas.membership;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MarketingMessageRepository extends JpaRepository<MarketingMessage, Long> {
    List<MarketingMessage> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
}
