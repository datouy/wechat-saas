package com.linlituan.saas.community;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MemberAddressRepository extends JpaRepository<MemberAddress, Long> {
    List<MemberAddress> findByTenantIdAndMemberIdOrderByIsDefaultDescCreatedAtDesc(Long tenantId, Long memberId);
    Optional<MemberAddress> findByIdAndTenantIdAndMemberId(Long id, Long tenantId, Long memberId);
    long countByTenantIdAndMemberId(Long tenantId, Long memberId);
}
