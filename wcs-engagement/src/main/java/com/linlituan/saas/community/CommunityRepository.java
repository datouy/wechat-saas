package com.linlituan.saas.community;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CommunityRepository extends JpaRepository<Community, Long> {
    List<Community> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<Community> findByIdAndTenantId(Long id, Long tenantId);
}
