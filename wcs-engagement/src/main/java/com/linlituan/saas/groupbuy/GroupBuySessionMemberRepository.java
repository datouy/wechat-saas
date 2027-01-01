package com.linlituan.saas.groupbuy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface GroupBuySessionMemberRepository extends JpaRepository<GroupBuySessionMember, Long> {
    Optional<GroupBuySessionMember> findByTenantIdAndActivityIdAndMemberId(Long tenantId, Long activityId, Long memberId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from GroupBuySessionMember m where m.tenantId = :tenantId "
            + "and m.activityId = :activityId and m.memberId = :memberId")
    Optional<GroupBuySessionMember> findForUpdateByActivityAndMember(@Param("tenantId") Long tenantId,
                                                                      @Param("activityId") Long activityId,
                                                                      @Param("memberId") Long memberId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from GroupBuySessionMember m where m.tenantId = :tenantId "
            + "and m.sessionId = :sessionId order by m.id")
    List<GroupBuySessionMember> findForUpdateBySession(@Param("tenantId") Long tenantId,
                                                       @Param("sessionId") Long sessionId);
    Optional<GroupBuySessionMember> findByTenantIdAndSessionIdAndMemberId(Long tenantId, Long sessionId, Long memberId);
    Optional<GroupBuySessionMember> findByTenantIdAndOrderId(Long tenantId, Long orderId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from GroupBuySessionMember m where m.tenantId = :tenantId and m.orderId = :orderId")
    Optional<GroupBuySessionMember> findForUpdateByOrderId(@Param("tenantId") Long tenantId,
                                                           @Param("orderId") Long orderId);
    List<GroupBuySessionMember> findByTenantIdAndSessionIdOrderByJoinedAtAsc(Long tenantId, Long sessionId);
    List<GroupBuySessionMember> findByTenantIdAndSessionIdAndPaymentStatus(Long tenantId, Long sessionId, String paymentStatus);
    long countByTenantIdAndSessionIdAndPaymentStatus(Long tenantId, Long sessionId, String paymentStatus);
}
