package com.linlituan.saas.community;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DeliveryBatchRepository extends JpaRepository<DeliveryBatch, Long> {
    List<DeliveryBatch> findByTenantIdOrderByBatchDateDescCreatedAtDesc(Long tenantId);
    Optional<DeliveryBatch> findByIdAndTenantId(Long id, Long tenantId);
}
