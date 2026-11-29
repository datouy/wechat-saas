package com.linlituan.saas.membership;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MarketingCampaignRepository extends JpaRepository<MarketingCampaign, Long> {
    List<MarketingCampaign> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
}
