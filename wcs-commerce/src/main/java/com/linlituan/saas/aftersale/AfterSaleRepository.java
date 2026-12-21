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
    long countByTenantIdAndStatus(Long tenantId, String status);

    @org.springframework.data.jpa.repository.Query("select count(a) from AfterSale a, Order o "
            + "where a.tenantId = :tenantId and o.tenantId = :tenantId and o.id = a.orderId "
            + "and a.status = :status and (:storeId is null or o.storeId = :storeId)")
    long countForScope(@org.springframework.data.repository.query.Param("tenantId") Long tenantId,
                       @org.springframework.data.repository.query.Param("storeId") Long storeId,
                       @org.springframework.data.repository.query.Param("status") String status);
    List<AfterSale> findTop100BySlaBreachedFalseAndStatusInAndSlaDeadlineBeforeOrderBySlaDeadlineAsc(
            List<String> statuses, Instant deadline);
}
