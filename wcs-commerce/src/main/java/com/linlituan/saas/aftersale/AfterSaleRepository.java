package com.linlituan.saas.aftersale;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.time.Instant;

public interface AfterSaleRepository extends JpaRepository<AfterSale, Long> {
    List<AfterSale> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
    List<AfterSale> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Page<AfterSale> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    @org.springframework.data.jpa.repository.Query("select a from AfterSale a, Order o "
            + "where a.tenantId = :tenantId and o.tenantId = :tenantId and o.id = a.orderId "
            + "and (:storeId is null or o.storeId = :storeId) order by a.createdAt desc")
    Page<AfterSale> findForScope(@org.springframework.data.repository.query.Param("tenantId") Long tenantId,
                                 @org.springframework.data.repository.query.Param("storeId") Long storeId,
                                 Pageable pageable);
    Optional<AfterSale> findByIdAndTenantId(Long id, Long tenantId);
    Optional<AfterSale> findByIdAndTenantIdAndMemberId(Long id, Long tenantId, Long memberId);
    Optional<AfterSale> findByTenantIdAndRefundNo(Long tenantId, String refundNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AfterSale a where a.id = :id and a.tenantId = :tenantId")
    Optional<AfterSale> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AfterSale a where a.id = :id and a.tenantId = :tenantId and a.memberId = :memberId")
    Optional<AfterSale> findByIdAndTenantIdAndMemberIdForUpdate(@Param("id") Long id,
                                                                 @Param("tenantId") Long tenantId,
                                                                 @Param("memberId") Long memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AfterSale a where a.tenantId = :tenantId and a.refundNo = :refundNo")
    Optional<AfterSale> findByTenantIdAndRefundNoForUpdate(@Param("tenantId") Long tenantId,
                                                            @Param("refundNo") String refundNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AfterSale a where a.tenantId = :tenantId and a.orderId = :orderId "
            + "and a.status in :statuses order by a.id")
    List<AfterSale> findByTenantIdAndOrderIdAndStatusInForUpdate(@Param("tenantId") Long tenantId,
                                                                  @Param("orderId") Long orderId,
                                                                  @Param("statuses") List<String> statuses);
    boolean existsByTenantIdAndOrderIdAndStatusIn(Long tenantId, Long orderId, List<String> statuses);
    List<AfterSale> findByTenantIdAndOrderIdAndStatusIn(Long tenantId, Long orderId, List<String> statuses);
    boolean existsByTenantIdAndOrderIdAndOrderItemIdAndStatusIn(Long tenantId, Long orderId,
                                                                 Long orderItemId, List<String> statuses);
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
