package com.linlituan.saas.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderInvoiceRepository extends JpaRepository<OrderInvoice, Long> {
    Optional<OrderInvoice> findByTenantIdAndOrderId(Long tenantId, Long orderId);
    Optional<OrderInvoice> findByIdAndTenantId(Long id, Long tenantId);
    List<OrderInvoice> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
    List<OrderInvoice> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
}
