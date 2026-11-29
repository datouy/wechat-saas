package com.linlituan.saas.aftersale;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.time.Instant;

public interface AfterSaleRepository extends JpaRepository<AfterSale, Long> {
    List<AfterSale> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
    List<AfterSale> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<AfterSale> findByIdAndTenantId(Long id, Long tenantId);
    Optional<AfterSale> findByIdAndTenantIdAndMemberId(Long id, Long tenantId, Long memberId);
    boolean existsByTenantIdAndOrderIdAndStatusIn(Long tenantId, Long orderId, List<String> statuses);
    List<AfterSale> findTop100BySlaBreachedFalseAndStatusInAndSlaDeadlineBeforeOrderBySlaDeadlineAsc(
            List<String> statuses, Instant deadline);
}
