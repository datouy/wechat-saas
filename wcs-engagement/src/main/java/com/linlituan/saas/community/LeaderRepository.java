package com.linlituan.saas.community;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LeaderRepository extends JpaRepository<Leader, Long> {
    List<Leader> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<Leader> findByIdAndTenantId(Long id, Long tenantId);
    Optional<Leader> findByTenantIdAndPickupPointIdAndStatus(Long tenantId, Long pickupPointId, String status);
}
