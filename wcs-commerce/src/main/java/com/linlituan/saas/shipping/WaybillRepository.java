package com.linlituan.saas.shipping;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WaybillRepository extends JpaRepository<Waybill, Long> {
    Optional<Waybill> findByTenantIdAndOrderId(Long tenantId, Long orderId);
}
