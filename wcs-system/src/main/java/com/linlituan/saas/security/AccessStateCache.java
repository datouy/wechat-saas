package com.linlituan.saas.security;

import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

@Component
public class AccessStateCache {
    private static final String REDIS_PREFIX = "saas:access-state:";
    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final StringRedisTemplate redis;
    private final boolean redisEnabled;
    private final Duration ttl = Duration.ofSeconds(15);

    public AccessStateCache(StringRedisTemplate redis, Environment environment) {
        this.redis = redis;
        this.redisEnabled = environment.getProperty("app.redis.enabled", Boolean.class, false);
    }

    public boolean get(String key, Supplier<Boolean> loader) {
        Boolean value = getValue(key, loader, Boolean.class);
        return Boolean.TRUE.equals(value);
    }
    public long getLong(String key, Supplier<Long> loader) {
        Long value = getValue(key, loader, Long.class);
        return value == null ? -1L : value;
    }
    private <T> T getValue(String key, Supplier<T> loader, Class<T> type) {
        if (redisEnabled) {
            boolean redisUnavailable = false;
            try {
                String cached = redis.opsForValue().get(REDIS_PREFIX + key);
                if (cached != null) {
                    T parsed = parse(cached, type);
                    if (parsed != null) return parsed;
                }
            } catch (Exception ignored) {
                redisUnavailable = true;
            }
            if (redisUnavailable) {
                Entry local = localEntry(key);
                if (local != null) return type.cast(local.value());
            }
            T loaded = loader.get();
            if (!writeRedis(key, loaded)) putLocal(key, loaded);
            return loaded;
        }
        Entry current = localEntry(key);
        if (current != null) return type.cast(current.value());
        T value = loader.get();
        putLocal(key, value);
        return value;
    }
    public void evictTenant(Long id) { evict("tenant:" + id); }
    public void evictUser(Long tenantId, Long id) {
        evict("user:" + tenantId + ":" + id);
        evict("auth-version:" + tenantId + ":" + id);
    }
    public void evictMember(Long tenantId, Long id) {
        evict("member:" + tenantId + ":" + id);
    }
    public void evictSession(Long tenantId, Long id) {
        evict("session:" + tenantId + ":" + id);
    }
    public void evictPrivacy(Long tenantId, Long memberId) {
        for (String scope : List.of("profile", "order", "delivery", "marketing", "personalization")) {
            evict("privacy:" + tenantId + ":" + memberId + ":" + scope);
        }
    }
    private void putLocal(String key, Object value) {
        if (entries.size() > 20_000) entries.clear();
        entries.put(key, new Entry(value, Instant.now().plus(ttl)));
    }
    private Entry localEntry(String key) {
        Entry current = entries.get(key);
        if (current == null) return null;
        if (current.expiresAt().isAfter(Instant.now())) return current;
        entries.remove(key, current);
        return null;
    }
    private boolean writeRedis(String key, Object value) {
        try {
            redis.opsForValue().set(REDIS_PREFIX + key, String.valueOf(value), ttl);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }
    private <T> T parse(String value, Class<T> type) {
        try {
            if (type == Boolean.class) return type.cast(Boolean.valueOf(value));
            if (type == Long.class) return type.cast(Long.valueOf(value));
        } catch (RuntimeException ignored) {
        }
        return null;
    }
    private void evict(String key) {
        afterCommit(() -> {
            entries.remove(key);
            if (redisEnabled) {
                try {
                    redis.delete(REDIS_PREFIX + key);
                } catch (Exception ignored) {
                }
            }
        });
    }
    private void afterCommit(Runnable eviction) {
        if (!org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            eviction.run();
            return;
        }
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override public void afterCommit() { eviction.run(); }
                });
    }
    private record Entry(Object value, Instant expiresAt) { }
}
