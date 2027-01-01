package com.linlituan.saas.order;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.List;

public interface OrderRepository extends JpaRepository<Order, Long> {
    Page<Order> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    @Query("select o from Order o where o.tenantId = :tenantId and "
            + "(o.orderNo like :pattern or o.pickupCode like :pattern)")
    Page<Order> searchByOrderNoOrPickupCode(@Param("tenantId") Long tenantId, @Param("pattern") String pattern, Pageable pageable);
    List<Order> findByTenantIdAndMemberIdInOrderByCreatedAtDesc(Long tenantId, java.util.Collection<Long> memberIds, Pageable pageable);
    Page<Order> findByTenantIdAndStatusOrderByCreatedAtDesc(Long tenantId, String status, Pageable pageable);
    Page<Order> findByTenantIdAndStoreIdOrderByCreatedAtDesc(Long tenantId, Long storeId, Pageable pageable);
    Page<Order> findByTenantIdAndStoreIdAndStatusOrderByCreatedAtDesc(
            Long tenantId, Long storeId, String status, Pageable pageable);
    long countByTenantIdAndCreatedAtAfter(Long tenantId, Instant after);
    long countByTenantIdAndStatus(Long tenantId, String status);
    long countByTenantId(Long tenantId);
    long countByTenantIdAndPaidAtIsNotNull(Long tenantId);
    long countByTenantIdAndStoreIdAndCreatedAtAfter(Long tenantId, Long storeId, Instant after);
    long countByTenantIdAndStoreIdAndStatus(Long tenantId, Long storeId, String status);
    long countByTenantIdAndPaidAtAfter(Long tenantId, Instant after);
    long countByTenantIdAndMemberIdAndMarketingActivityId(Long tenantId, Long memberId, Long marketingActivityId);
    long countByTenantIdAndMemberIdAndMarketingActivityIdAndStatusNotIn(
            Long tenantId, Long memberId, Long marketingActivityId, java.util.Collection<String> statuses);
    Optional<Order> findByIdAndTenantId(Long id, Long tenantId);
    java.util.List<Order> findByIdInAndTenantId(java.util.Collection<Long> ids, Long tenantId);
    Optional<Order> findByTenantIdAndIdempotencyKey(Long tenantId, String idempotencyKey);
    java.util.List<Order> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
    java.util.List<Order> findByTenantIdAndPaidAtBetween(Long tenantId, Instant from, Instant to);
    Optional<Order> findByOrderNo(String orderNo);
    Optional<Order> findByTenantIdAndOrderNo(Long tenantId, String orderNo);
    Optional<Order> findByTenantIdAndPickupCode(Long tenantId, String pickupCode);
    java.util.List<Order> findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(String status, Instant createdAt);
    java.util.List<Order> findTop100ByStatusAndPaymentModeAndCreatedAtBetweenOrderByCreatedAtAsc(
            String status, String paymentMode, Instant from, Instant to);
    java.util.List<Order> findTop100ByStatusAndPaymentModeAndCancelledAtAfterAndPaymentReconciledAtIsNullOrderByCancelledAtAsc(
            String status, String paymentMode, Instant cancelledAt);
    java.util.List<Order> findTop100ByPaymentModeAndLatePaymentAtIsNotNullAndPaymentReconciledAtIsNullOrderByLatePaymentAtAsc(
            String paymentMode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id and o.tenantId = :tenantId")
    Optional<Order> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    @Query("select coalesce(sum(o.payAmountCent), 0) from Order o where o.tenantId = :tenantId "
            + "and o.paidAt >= :after and o.status in ('PAID','DELIVERING','COMPLETED','REFUNDED')")
    long sumPaidSince(@Param("tenantId") Long tenantId, @Param("after") Instant after);

    @Query("select coalesce(sum(o.payAmountCent), 0) from Order o where o.tenantId = :tenantId "
            + "and o.storeId = :storeId and o.paidAt >= :after and o.status in ('PAID','DELIVERING','COMPLETED','REFUNDED')")
    long sumPaidSinceForStore(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                              @Param("after") Instant after);
}

