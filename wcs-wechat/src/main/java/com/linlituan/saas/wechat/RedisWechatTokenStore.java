package com.linlituan.saas.wechat;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true")
public class RedisWechatTokenStore implements WechatTokenStore {
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);
    private final StringRedisTemplate redis;

    public RedisWechatTokenStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public String get(Long tenantId) {
        return redis.opsForValue().get(tokenKey(tenantId));
    }

    @Override
    public void put(Long tenantId, String token, Duration ttl) {
        redis.opsForValue().set(tokenKey(tenantId), token, ttl);
    }

    @Override
    public boolean tryLock(Long tenantId, String owner, Duration ttl) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(lockKey(tenantId), owner, ttl));
    }

    @Override
    public void unlock(Long tenantId, String owner) {
        redis.execute(UNLOCK_SCRIPT, List.of(lockKey(tenantId)), owner);
    }

    private String tokenKey(Long tenantId) {
        return "wechat:access-token:" + tenantId;
    }

    private String lockKey(Long tenantId) {
        return "wechat:access-token-lock:" + tenantId;
    }
}
