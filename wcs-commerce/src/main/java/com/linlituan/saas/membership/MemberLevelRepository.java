package com.linlituan.saas.membership;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MemberLevelRepository extends JpaRepository<MemberLevel, Long> {
    List<MemberLevel> findByTenantIdOrderByMinSpentCentAscMinOrdersAsc(Long tenantId);
    List<MemberLevel> findByTenantIdAndEnabledTrueOrderByMinSpentCentAscMinOrdersAsc(Long tenantId);
    Optional<MemberLevel> findByIdAndTenantId(Long id, Long tenantId);
}
