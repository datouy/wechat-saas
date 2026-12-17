package com.linlituan.saas.scheduling;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Component
public class DistributedJobLock {
    private static final Logger log = LoggerFactory.getLogger(DistributedJobLock.class);
    private static final DefaultRedisScript<Long> UNLOCK = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);
    private final StringRedisTemplate redis;
    private final boolean redisEnabled;
    private final ConcurrentHashMap<String, ReentrantLock> localLocks = new ConcurrentHashMap<>();

    public DistributedJobLock(StringRedisTemplate redis, Environment environment) {
        this.redis = redis;
        this.redisEnabled = environment.getProperty("app.redis.enabled", Boolean.class, false);
    }

    public boolean tryRun(String jobKey, long leaseSeconds, Runnable action) {
        String redisKey = "scheduler:lock:" + jobKey;
        String owner = UUID.randomUUID().toString();
        Duration lease = Duration.ofSeconds(Math.max(10, leaseSeconds));
        if (redisEnabled) {
            boolean acquired;
            try {
                acquired = Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(redisKey, owner, lease));
            } catch (Exception ex) {
                log.warn("Redis job lock unavailable for {}; using process-local fallback: {}", jobKey, ex.getMessage());
                acquired = false;
                return runLocal(redisKey, action);
            }
            if (!acquired) return false;
            try { action.run(); }
            finally {
                try { redis.execute(UNLOCK, List.of(redisKey), owner); }
                catch (Exception ex) { log.warn("Unable to release job lock {}: {}", jobKey, ex.getMessage()); }
            }
            return true;
        }
        return runLocal(redisKey, action);
    }

    private boolean runLocal(String redisKey, Runnable action) {
        ReentrantLock lock = localLocks.computeIfAbsent(redisKey, ignored -> new ReentrantLock());
        if (!lock.tryLock()) return false;
        try { action.run(); return true; }
        finally {
            lock.unlock();
            localLocks.remove(redisKey, lock);
        }
    }
}
