package com.linlituan.saas.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;

public interface OrderInvoiceRepository extends JpaRepository<OrderInvoice, Long> {
    Optional<OrderInvoice> findByTenantIdAndOrderId(Long tenantId, Long orderId);
    Optional<OrderInvoice> findByIdAndTenantId(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from OrderInvoice i where i.id = :id and i.tenantId = :tenantId")
    Optional<OrderInvoice> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
    List<OrderInvoice> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
    List<OrderInvoice> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Page<OrderInvoice> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    @Query("select i from OrderInvoice i, Order o where i.tenantId = :tenantId and o.tenantId = :tenantId "
            + "and o.id = i.orderId and (:storeId is null or o.storeId = :storeId) order by i.createdAt desc")
    Page<OrderInvoice> findForScope(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                    Pageable pageable);
}
