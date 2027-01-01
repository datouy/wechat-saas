package com.linlituan.saas.finance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.Optional;

public interface GatewayTransactionRepository extends JpaRepository<GatewayTransaction, Long> {
    Optional<GatewayTransaction> findByTenantIdAndTransactionNo(Long tenantId, String transactionNo);
    List<GatewayTransaction> findByTenantIdOrderByOccurredAtDesc(Long tenantId);
    Page<GatewayTransaction> findByTenantIdOrderByOccurredAtDesc(Long tenantId, Pageable pageable);
}
