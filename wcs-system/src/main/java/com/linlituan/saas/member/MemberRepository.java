package com.linlituan.saas.member;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {
    Page<Member> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    Page<Member> findByTenantIdAndNicknameContainingIgnoreCaseOrderByCreatedAtDesc(Long tenantId, String keyword, Pageable pageable);
    Optional<Member> findByIdAndTenantId(Long id, Long tenantId);
    java.util.List<Member> findByIdInAndTenantId(java.util.Collection<Long> ids, Long tenantId);
    Optional<Member> findByTenantIdAndOpenid(Long tenantId, String openid);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.tenantId = :tenantId and m.openid = :openid")
    Optional<Member> findByTenantIdAndOpenidForUpdate(@Param("tenantId") Long tenantId,
                                                      @Param("openid") String openid);
    long countByTenantId(Long tenantId);
    java.util.List<Member> findByTenantId(Long tenantId);
    java.util.List<Member> findByTenantIdAndLevelId(Long tenantId, Long levelId);
    @Query("select m from Member m where m.tenantId = :tenantId and (:levelId is null or m.levelId = :levelId) " +
            "and (:minOrders is null or m.orderCount >= :minOrders) and m.id > :afterId order by m.id")
    java.util.List<Member> findCampaignAudience(@Param("tenantId") Long tenantId, @Param("levelId") Long levelId,
            @Param("minOrders") Integer minOrders, @Param("afterId") Long afterId, Pageable pageable);
    @Query("select m from Member m where m.tenantId = :tenantId and m.id in " +
            "(select l.memberId from MemberTagLink l where l.tenantId = :tenantId and l.tagId = :tagId) " +
            "and m.id > :afterId order by m.id")
    java.util.List<Member> findCampaignTagAudience(@Param("tenantId") Long tenantId, @Param("tagId") Long tagId,
            @Param("afterId") Long afterId, Pageable pageable);
    @Query("select count(m) from Member m where m.tenantId = :tenantId " +
            "and (:audience = 'ALL' or (:audience = 'LEVEL' and m.levelId = :levelId) " +
            "or (:audience = 'REPURCHASE' and m.orderCount >= :minOrders) " +
            "or (:audience = 'TAG' and exists (select l.id from MemberTagLink l where l.tenantId = :tenantId and l.tagId = :tagId and l.memberId = m.id)))")
    long countCampaignAudience(@Param("tenantId") Long tenantId, @Param("audience") String audience,
            @Param("levelId") Long levelId, @Param("tagId") Long tagId, @Param("minOrders") Integer minOrders);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.id = :id and m.tenantId = :tenantId")
    Optional<Member> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
}

