package com.linlituan.saas.promotion.seckill;

import com.linlituan.saas.promotion.MarketingActivityRepository;
import com.linlituan.saas.scheduling.ScheduledJobLocked;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;

@Component
public class SeckillRedisReconciliationWorker {
    private final SeckillOrderRequestRepository requests;
    private final MarketingActivityRepository activities;
    private final SeckillRedisService redis;
    private final TransactionTemplate transactions;

    public SeckillRedisReconciliationWorker(SeckillOrderRequestRepository requests, MarketingActivityRepository activities,
                                            SeckillRedisService redis, PlatformTransactionManager manager) {
        this.requests = requests; this.activities = activities; this.redis = redis;
        this.transactions = new TransactionTemplate(manager);
    }

    @Scheduled(fixedDelayString = "${app.seckill.reconcile-ms:60000}", initialDelayString = "${app.seckill.reconcile-ms:60000}")
    @ScheduledJobLocked(key = "seckill-reconcile", leaseSeconds = 300)
    public void reconcile() {
        for (SeckillOrderRequest row : requests.findTop100ByRedisRestoredFalseAndStatusOrderByIdAsc("FAILED")) {
            if (Boolean.TRUE.equals(transactions.execute(status -> release(row.getId())))) {
                if (!redis.restore(row.getTenantId(), row.getActivityId(), row.getMemberId(), row.getId(), row.getQuantity())) {
                    transactions.executeWithoutResult(status -> requests.findForUpdate(row.getId()).ifPresent(current -> {
                        current.setRedisRestored(false); requests.save(current);
                    }));
                }
            }
        }
        activities.findTop100ByActivityTypeAndEnabledTrue("SECKILL").forEach(activity -> {
            // Refreshing from used_stock would overwrite live reservations. Redis is
            // only warmed when absent; durable requests drive all compensations.
            if (Boolean.TRUE.equals(org.springframework.transaction.support.TransactionSynchronizationManager
                    .isActualTransactionActive())) return;
            redis.warmIfAbsent(activity);
        });
    }

    private boolean release(Long id) {
        SeckillOrderRequest row = requests.findForUpdate(id).orElse(null);
        if (row == null || !"FAILED".equals(row.getStatus()) || row.getRedisRestored()) return false;
        row.setRedisRestored(true); requests.save(row); return true;
    }
}
