package com.linlituan.saas.membership;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MemberTagRepository extends JpaRepository<MemberTag, Long> {
    List<MemberTag> findByTenantIdOrderByCreatedAtAsc(Long tenantId);
    Optional<MemberTag> findByIdAndTenantId(Long id, Long tenantId);
}
