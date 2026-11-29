package com.linlituan.saas.membership;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PointsRedemptionRepository extends JpaRepository<PointsRedemption, Long> {
    List<PointsRedemption> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
}
