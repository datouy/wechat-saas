package com.linlituan.saas.wechat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {
    List<NotificationDelivery> findTop100ByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<NotificationDelivery> findTop50ByStatusOrderByCreatedAtAsc(String status);
    @org.springframework.data.jpa.repository.Query("select d from NotificationDelivery d where d.status in ('PENDING','FAILED') and (d.nextAttemptAt is null or d.nextAttemptAt <= :now) order by d.createdAt")
    List<NotificationDelivery> findReady(@org.springframework.data.repository.query.Param("now") java.time.Instant now,
                                         org.springframework.data.domain.Pageable pageable);
    @org.springframework.data.jpa.repository.Query("select d from NotificationDelivery d where d.status = 'SENDING' and d.claimedAt < :expired order by d.createdAt")
    List<NotificationDelivery> findExpiredClaims(@org.springframework.data.repository.query.Param("expired") java.time.Instant expired,
                                                 org.springframework.data.domain.Pageable pageable);
    List<NotificationDelivery> findByNotificationIdOrderByCreatedAtAsc(Long notificationId);
    long countByTenantIdAndStatus(Long tenantId, String status);

    @Modifying
    @Query("update NotificationDelivery d set d.status = 'SENDING', d.claimOwner = :owner, d.claimedAt = :now " +
            "where d.id = :id and d.status in ('PENDING','FAILED') " +
            "and (d.nextAttemptAt is null or d.nextAttemptAt <= :now)")
    int claim(@Param("id") Long id, @Param("owner") String owner, @Param("now") java.time.Instant now);

    @Modifying
    @Query("update NotificationDelivery d set d.status = :status, d.attempts = d.attempts + 1, " +
            "d.providerMessageId = :providerId, d.sentAt = :sentAt, d.nextAttemptAt = :nextAttemptAt, " +
            "d.errorMessage = :error, d.claimOwner = null, d.claimedAt = null " +
            "where d.id = :id and d.status = 'SENDING' and d.claimOwner = :owner")
    int finishClaim(@Param("id") Long id, @Param("owner") String owner, @Param("status") String status,
                    @Param("providerId") String providerId, @Param("sentAt") java.time.Instant sentAt,
                    @Param("nextAttemptAt") java.time.Instant nextAttemptAt, @Param("error") String error);

    @Modifying
    @Query("update NotificationDelivery d set d.status = 'FAILED', d.nextAttemptAt = :nextAttemptAt, " +
            "d.claimOwner = null, d.claimedAt = null " +
            "where d.id = :id and d.status = 'SENDING' and d.claimedAt < :expired")
    int releaseExpiredClaim(@Param("id") Long id, @Param("expired") java.time.Instant expired,
                            @Param("nextAttemptAt") java.time.Instant nextAttemptAt);
}
