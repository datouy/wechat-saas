package com.linlituan.saas.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.time.Instant;
import java.util.Optional;

public interface OrderRefundRepository extends JpaRepository<OrderRefund, Long> {
    List<OrderRefund> findByTenantIdAndOrderIdOrderByCreatedAtDesc(Long tenantId, Long orderId);
    Optional<OrderRefund> findByTenantIdAndIdempotencyKey(Long tenantId, String idempotencyKey);
    Optional<OrderRefund> findByRefundNo(String refundNo);
    Optional<OrderRefund> findByTenantIdAndRefundNo(Long tenantId, String refundNo);
    List<OrderRefund> findTop100ByStatusOrderByCreatedAtAsc(String status);
    List<OrderRefund> findTop100ByStatusAndSubmittingAtBeforeOrderByCreatedAtAsc(String status, Instant before);
    List<OrderRefund> findTop50ByStatusOrderByCreatedAtAsc(String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from OrderRefund r where r.tenantId = :tenantId and r.refundNo = :refundNo")
    Optional<OrderRefund> findByTenantIdAndRefundNoForUpdate(@Param("tenantId") Long tenantId,
                                                             @Param("refundNo") String refundNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from OrderRefund r where r.id = :id")
    Optional<OrderRefund> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from OrderRefund r where r.tenantId = :tenantId and r.idempotencyKey = :key")
    Optional<OrderRefund> findByTenantIdAndIdempotencyKeyForUpdate(@Param("tenantId") Long tenantId,
                                                                   @Param("key") String key);
}

