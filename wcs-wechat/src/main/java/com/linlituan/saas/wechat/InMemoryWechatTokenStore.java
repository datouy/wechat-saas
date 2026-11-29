package com.linlituan.saas.wechat;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "false", matchIfMissing = true)
public class InMemoryWechatTokenStore implements WechatTokenStore {
    private final Map<Long, Value> tokens = new ConcurrentHashMap<>();
    private final Map<Long, Value> locks = new ConcurrentHashMap<>();

    @Override
    public String get(Long tenantId) {
        Value value = tokens.get(tenantId);
        if (value == null || value.expiresAt().isBefore(Instant.now())) {
            tokens.remove(tenantId);
            return null;
        }
        return value.value();
    }

    @Override
    public void put(Long tenantId, String token, Duration ttl) {
        tokens.put(tenantId, new Value(token, Instant.now().plus(ttl)));
    }

    @Override
    public boolean tryLock(Long tenantId, String owner, Duration ttl) {
        Instant now = Instant.now();
        Value current = locks.get(tenantId);
        if (current != null && current.expiresAt().isAfter(now)) return false;
        return locks.compute(tenantId, (key, existing) ->
                existing == null || existing.expiresAt().isBefore(now)
                        ? new Value(owner, now.plus(ttl)) : existing).value().equals(owner);
    }

    @Override
    public void unlock(Long tenantId, String owner) {
        locks.computeIfPresent(tenantId, (key, value) -> value.value().equals(owner) ? null : value);
    }

    private record Value(String value, Instant expiresAt) {
    }
}
