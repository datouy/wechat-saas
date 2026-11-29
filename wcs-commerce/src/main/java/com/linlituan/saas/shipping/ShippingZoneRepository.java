package com.linlituan.saas.shipping;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ShippingZoneRepository extends JpaRepository<ShippingZone, Long> {
    List<ShippingZone> findByTenantIdAndTemplateIdOrderByIdAsc(Long tenantId, Long templateId);
    void deleteByTenantIdAndTemplateId(Long tenantId, Long templateId);
}
