package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiException;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LoginAttemptGuard {
    private final StringRedisTemplate redis;
    private final boolean redisEnabled;
    private final Map<String, Attempt> local = new ConcurrentHashMap<>();

    public LoginAttemptGuard(StringRedisTemplate redis, Environment environment) {
        this.redis = redis;
        this.redisEnabled = environment.getProperty("app.redis.enabled", Boolean.class, false);
    }

    public void assertAllowed(String key, int maxFailures, Duration window) {
        if (redisEnabled) {
            Boolean locked = null;
            try {
                locked = redis.hasKey(lockKey(key));
            } catch (Exception ignored) { /* use process-local fallback */ }
            if (Boolean.TRUE.equals(locked)) throw blocked();
            if (locked != null) return;
        }
        Attempt attempt = local.get(key);
        Instant now = Instant.now();
        if (attempt == null) return;
        if (attempt.blockedUntil() != null && attempt.blockedUntil().isAfter(now)) throw blocked();
        if (attempt.windowEndsAt() != null && !attempt.windowEndsAt().isAfter(now)) local.remove(key);
    }

    public void failure(String key, int maxFailures, Duration window) {
        try {
            if (redisEnabled) {
                Long count = redis.opsForValue().increment(attemptKey(key));
                redis.expire(attemptKey(key), window);
                if (count != null && count >= maxFailures) {
                    redis.opsForValue().set(lockKey(key), "1", window);
                    redis.delete(attemptKey(key));
                }
                return;
            }
        } catch (Exception ignored) { /* use process-local fallback */ }
        local.compute(key, (ignored, current) -> {
            Instant now = Instant.now();
            if (current == null || !current.windowEndsAt().isAfter(now)) {
                return new Attempt(1, now.plus(window), null);
            }
            int count = current.count() + 1;
            return new Attempt(count, current.windowEndsAt(),
                    count >= maxFailures ? now.plus(window) : current.blockedUntil());
        });
    }

    public void success(String key) {
        local.remove(key);
        try {
            if (redisEnabled) redis.delete(java.util.List.of(attemptKey(key), lockKey(key)));
        } catch (Exception ignored) { /* local cleanup is still authoritative for this process */ }
    }

    private ApiException blocked() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "LOGIN_RATE_LIMITED",
                "登录失败次数过多，请稍后再试");
    }

    private String attemptKey(String key) { return "auth:login:attempt:" + key; }
    private String lockKey(String key) { return "auth:login:lock:" + key; }
    private record Attempt(int count, Instant windowEndsAt, Instant blockedUntil) { }
}
