package com.linlituan.saas;

import com.linlituan.saas.scheduling.DistributedJobLock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class DistributedJobLockIntegrationTest {
    @Autowired private DistributedJobLock locks;

    @Test
    void overlappingLocalJobIsSkippedAndLockIsReleased() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger executions = new AtomicInteger();
        try (var executor = Executors.newSingleThreadExecutor()) {
            var first = executor.submit(() -> locks.tryRun("test-overlap", 30, () -> {
                executions.incrementAndGet(); entered.countDown();
                try { release.await(); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            }));
            assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS));
            AtomicBoolean second = new AtomicBoolean(false);
            assertFalse(locks.tryRun("test-overlap", 30, () -> { executions.incrementAndGet(); second.set(true); }));
            assertFalse(second.get());
            release.countDown();
            assertTrue(first.get());
        }
        assertTrue(locks.tryRun("test-overlap", 30, executions::incrementAndGet));
        assertTrue(executions.get() == 2);
    }
}
