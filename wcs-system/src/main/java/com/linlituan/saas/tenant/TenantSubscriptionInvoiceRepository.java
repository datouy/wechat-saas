package com.linlituan.saas.tenant;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TenantSubscriptionInvoiceRepository extends JpaRepository<TenantSubscriptionInvoice, Long> {
    List<TenantSubscriptionInvoice> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<TenantSubscriptionInvoice> findByIdAndTenantId(Long id, Long tenantId);
    Optional<TenantSubscriptionInvoice> findByRenewalKey(String renewalKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from TenantSubscriptionInvoice i where i.id = :id and i.tenantId = :tenantId")
    Optional<TenantSubscriptionInvoice> findByIdAndTenantIdForUpdate(@Param("id") Long id,
                                                                      @Param("tenantId") Long tenantId);
}
