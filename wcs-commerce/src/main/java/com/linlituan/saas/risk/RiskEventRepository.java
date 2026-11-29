package com.linlituan.saas.risk;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RiskEventRepository extends JpaRepository<RiskEvent, Long> {
    List<RiskEvent> findTop200ByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<RiskEvent> findTop200ByTenantIdAndDecisionOrderByCreatedAtDesc(Long tenantId, String decision);
}
