package com.linlituan.saas.ranking;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RankingConfigRepository extends JpaRepository<RankingConfig, Long> {
    List<RankingConfig> findByTenantIdOrderByRankingTypeAsc(Long tenantId);
    Optional<RankingConfig> findByTenantIdAndRankingType(Long tenantId, String rankingType);
}
