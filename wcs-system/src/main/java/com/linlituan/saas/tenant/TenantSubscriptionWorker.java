package com.linlituan.saas.tenant;

import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class TenantSubscriptionWorker {
    private final TenantSubscriptionService subscriptions;

    public TenantSubscriptionWorker(TenantSubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Scheduled(fixedDelayString = "${app.subscription.poll-ms:300000}",
            initialDelayString = "${app.subscription.initial-delay-ms:60000}")
    @ScheduledJobLocked(key = "tenant-subscription-expiry", leaseSeconds = 300)
    public void reconcile() {
        subscriptions.reconcileDue(Instant.now(), 100);
    }
}
