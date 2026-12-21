package com.linlituan.saas.auth;

import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Refresh rotation creates a row for every successful refresh. Expired and
 * revoked rows are retained briefly for replay forensics, then removed in a
 * locked background pass so the session table stays bounded.
 */
@Component
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class RefreshSessionCleanupWorker {
    private static final Logger log = LoggerFactory.getLogger(RefreshSessionCleanupWorker.class);
    private final RefreshTokenService tokens;

    public RefreshSessionCleanupWorker(RefreshTokenService tokens) {
        this.tokens = tokens;
    }

    @Scheduled(cron = "${app.auth.session-cleanup-cron:0 35 3 * * *}", zone = "Asia/Shanghai")
    @ScheduledJobLocked(key = "refresh-session-cleanup", leaseSeconds = 1800)
    public void cleanup() {
        int deleted = tokens.deleteExpired(Duration.ofDays(7));
        if (deleted > 0) log.info("Removed {} expired refresh sessions", deleted);
    }
}
