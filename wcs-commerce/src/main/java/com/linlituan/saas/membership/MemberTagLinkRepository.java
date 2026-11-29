package com.linlituan.saas.membership;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MemberTagLinkRepository extends JpaRepository<MemberTagLink, Long> {
    List<MemberTagLink> findByTenantIdAndMemberId(Long tenantId, Long memberId);
    List<MemberTagLink> findByTenantIdAndTagId(Long tenantId, Long tagId);
    boolean existsByTenantIdAndMemberIdAndTagId(Long tenantId, Long memberId, Long tagId);
}
