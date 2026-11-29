package com.linlituan.saas.community;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CommissionRepository extends JpaRepository<Commission, Long> {
    List<Commission> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<Commission> findByTenantIdAndOrderId(Long tenantId, Long orderId);
    Optional<Commission> findByIdAndTenantId(Long id, Long tenantId);
}
