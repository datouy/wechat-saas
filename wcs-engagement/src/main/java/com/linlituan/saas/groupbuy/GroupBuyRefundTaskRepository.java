package com.linlituan.saas.groupbuy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GroupBuyRefundTaskRepository extends JpaRepository<GroupBuyRefundTask, Long> {
    Optional<GroupBuyRefundTask> findByTenantIdAndOrderId(Long tenantId, Long orderId);
    List<GroupBuyRefundTask> findByTenantIdAndSessionIdOrderByIdAsc(Long tenantId, Long sessionId);
    List<GroupBuyRefundTask> findTop100ByStatusInAndNextAttemptAtBeforeOrderByCreatedAtAsc(
            Collection<String> statuses, Instant before);

    @Modifying
    @Query("update GroupBuyRefundTask t set t.status = 'PROCESSING', " +
            "t.attempts = t.attempts + 1, t.nextAttemptAt = :lease " +
            "where t.id = :id and t.status in ('PENDING','RETRY','PROCESSING') " +
            "and t.nextAttemptAt < :now")
    int claim(@Param("id") Long id, @Param("now") Instant now, @Param("lease") Instant lease);
}
