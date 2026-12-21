package com.linlituan.saas.shipping;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShippingTemplateRepository extends JpaRepository<ShippingTemplate, Long> {
    List<ShippingTemplate> findByTenantIdOrderByIsDefaultDescCreatedAtAsc(Long tenantId);
    Optional<ShippingTemplate> findByIdAndTenantId(Long id, Long tenantId);
    Optional<ShippingTemplate> findFirstByTenantIdAndEnabledTrueOrderByIsDefaultDescIdAsc(Long tenantId);
    long countByTenantIdAndEnabledTrue(Long tenantId);
}
