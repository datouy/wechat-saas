package com.linlituan.saas.promotion.seckill;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SeckillOrderRequestRepository extends JpaRepository<SeckillOrderRequest, Long> {
    Optional<SeckillOrderRequest> findByTenantIdAndMemberIdAndIdempotencyKey(
            Long tenantId, Long memberId, String idempotencyKey);
    Optional<SeckillOrderRequest> findByTenantIdAndMemberIdAndRequestNo(
            Long tenantId, Long memberId, String requestNo);
    List<SeckillOrderRequest> findTop100ByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<SeckillOrderRequest> findTop50ByStatusOrderByCreatedAtAsc(String status);
    @Query("select r from SeckillOrderRequest r where r.status = 'PROCESSING' and r.processingStartedAt < :expired")
    List<SeckillOrderRequest> findExpiredProcessing(@Param("expired") java.time.Instant expired);
    List<SeckillOrderRequest> findTop100ByRedisRestoredFalseAndStatusOrderByIdAsc(String status);
    java.util.Optional<SeckillOrderRequest> findByOrderId(Long orderId);
    java.util.Optional<SeckillOrderRequest> findByTenantIdAndOrderIdAndActivityId(
            Long tenantId, Long orderId, Long activityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SeckillOrderRequest r where r.id = :id")
    Optional<SeckillOrderRequest> findForUpdate(@Param("id") Long id);
}
