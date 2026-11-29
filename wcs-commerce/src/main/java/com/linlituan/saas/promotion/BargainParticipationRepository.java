package com.linlituan.saas.promotion;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface BargainParticipationRepository extends JpaRepository<BargainParticipation, Long> {
    Optional<BargainParticipation> findByTenantIdAndActivityIdAndMemberId(Long tenantId, Long activityId, Long memberId);
    Optional<BargainParticipation> findByIdAndTenantId(Long id, Long tenantId);
}
