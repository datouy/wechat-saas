package com.linlituan.saas.promotion;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;

public interface FullReductionRuleRepository extends JpaRepository<FullReductionRule, Long> {
    List<FullReductionRule> findByTenantIdAndEnabledTrueAndStartAtBeforeAndEndAtAfter(
            Long tenantId, Instant start, Instant end);
    List<FullReductionRule> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
}
