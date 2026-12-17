package com.linlituan.saas.wechat;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, Long> {
    List<NotificationOutbox> findTop50ByTenantIdOrderByCreatedAtDesc(Long tenantId);

    @Query("select n from NotificationOutbox n where n.status in ('QUEUED','FAILED') " +
            "and (n.nextAttemptAt is null or n.nextAttemptAt <= :now) order by n.createdAt")
    List<NotificationOutbox> findReadyForDelivery(@Param("now") Instant now, Pageable pageable);
    @Query("select n from NotificationOutbox n where n.status = 'SENDING' and n.claimedAt < :expired order by n.createdAt")
    List<NotificationOutbox> findExpiredClaims(@Param("expired") Instant expired, Pageable pageable);
    @org.springframework.data.jpa.repository.Modifying
    @Query("update NotificationOutbox n set n.status = 'SENDING', n.claimOwner = :owner, n.claimedAt = :now " +
            "where n.id = :id and n.status in ('QUEUED','FAILED') and (n.nextAttemptAt is null or n.nextAttemptAt <= :now)")
    int claim(@Param("id") Long id, @Param("owner") String owner, @Param("now") Instant now);
    @org.springframework.data.jpa.repository.Modifying
    @Query("update NotificationOutbox n set n.status = :status, n.attempts = n.attempts + 1, " +
            "n.sentAt = :sentAt, n.nextAttemptAt = :nextAttemptAt, n.error = :error, " +
            "n.idempotencyKey = coalesce(n.idempotencyKey, concat('outbox-', n.id)), " +
            "n.claimOwner = null, n.claimedAt = null " +
            "where n.id = :id and n.status = 'SENDING' and n.claimOwner = :owner")
    int finishClaim(@Param("id") Long id, @Param("owner") String owner, @Param("status") String status,
                    @Param("sentAt") Instant sentAt, @Param("nextAttemptAt") Instant nextAttemptAt,
                    @Param("error") String error);
    @org.springframework.data.jpa.repository.Modifying
    @Query("update NotificationOutbox n set n.status = 'FAILED', n.nextAttemptAt = :now, " +
            "n.claimOwner = null, n.claimedAt = null " +
            "where n.id = :id and n.status = 'SENDING' and n.claimedAt < :expired")
    int releaseExpiredClaim(@Param("id") Long id, @Param("expired") Instant expired, @Param("now") Instant now);
}

