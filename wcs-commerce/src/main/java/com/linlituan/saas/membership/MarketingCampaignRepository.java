package com.linlituan.saas.membership;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface MarketingCampaignRepository extends JpaRepository<MarketingCampaign, Long> {
    List<MarketingCampaign> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<MarketingCampaign> findTop10ByStatusOrderByIdAsc(String status);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from MarketingCampaign c where c.id = :id and c.tenantId = :tenantId")
    Optional<MarketingCampaign> findForUpdate(Long id, Long tenantId);
}
