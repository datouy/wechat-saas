package com.linlituan.saas.groupbuy;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GroupBuySessionMemberRepository extends JpaRepository<GroupBuySessionMember, Long> {
    Optional<GroupBuySessionMember> findByTenantIdAndActivityIdAndMemberId(Long tenantId, Long activityId, Long memberId);
    Optional<GroupBuySessionMember> findByTenantIdAndSessionIdAndMemberId(Long tenantId, Long sessionId, Long memberId);
    Optional<GroupBuySessionMember> findByTenantIdAndOrderId(Long tenantId, Long orderId);
    List<GroupBuySessionMember> findByTenantIdAndSessionIdOrderByJoinedAtAsc(Long tenantId, Long sessionId);
    List<GroupBuySessionMember> findByTenantIdAndSessionIdAndPaymentStatus(Long tenantId, Long sessionId, String paymentStatus);
    long countByTenantIdAndSessionIdAndPaymentStatus(Long tenantId, Long sessionId, String paymentStatus);
}
