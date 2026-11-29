package com.linlituan.saas.promotion;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BargainHelperRepository extends JpaRepository<BargainHelper, Long> {
    boolean existsByParticipationIdAndMemberId(Long participationId, Long memberId);
    long countByParticipationId(Long participationId);
}
