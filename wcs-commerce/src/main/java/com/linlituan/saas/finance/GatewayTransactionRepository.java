package com.linlituan.saas.finance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface GatewayTransactionRepository extends JpaRepository<GatewayTransaction, Long> {
    Optional<GatewayTransaction> findByTenantIdAndTransactionNo(Long tenantId, String transactionNo);
    List<GatewayTransaction> findByTenantIdOrderByOccurredAtDesc(Long tenantId);
}
