package com.linlituan.saas.membership;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MarketingMessageRepository extends JpaRepository<MarketingMessage, Long> {
    List<MarketingMessage> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
    boolean existsByTenantIdAndCampaignIdAndMemberId(Long tenantId, Long campaignId, Long memberId);
    long countByTenantIdAndCampaignId(Long tenantId, Long campaignId);
    List<MarketingMessage> findTop100ByTenantIdAndMemberIdAndIdGreaterThanOrderByIdAsc(Long tenantId, Long memberId, Long id);
    List<MarketingMessage> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId,
            org.springframework.data.domain.Pageable pageable);
}
