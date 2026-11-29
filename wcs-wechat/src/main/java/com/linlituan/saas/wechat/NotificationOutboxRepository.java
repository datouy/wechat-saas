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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from NotificationOutbox n where n.status in ('QUEUED','FAILED') " +
            "and (n.nextAttemptAt is null or n.nextAttemptAt <= :now) order by n.createdAt")
    List<NotificationOutbox> findReadyForDelivery(@Param("now") Instant now, Pageable pageable);
}

