package com.linlituan.saas;

import com.linlituan.saas.security.AccessStateCache;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

class AccessStateCacheTest {
    @Test
    void redisEntryIsSharedAcrossCacheInstances() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        Environment environment = mock(Environment.class);
        when(environment.getProperty("app.redis.enabled", Boolean.class, false)).thenReturn(true);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("saas:access-state:tenant:1")).thenReturn("false");
        AccessStateCache cache = new AccessStateCache(redis, environment);
        AtomicInteger loads = new AtomicInteger();

        assertFalse(cache.get("tenant:1", () -> { loads.incrementAndGet(); return true; }));
        assertEquals(0, loads.get());
    }

    @Test
    void evictionDeletesRedisStateForAllInstances() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        Environment environment = mock(Environment.class);
        when(environment.getProperty("app.redis.enabled", Boolean.class, false)).thenReturn(true);
        when(redis.opsForValue()).thenReturn(values);
        AccessStateCache cache = new AccessStateCache(redis, environment);

        cache.evictTenant(9L);

        verify(redis).delete("saas:access-state:tenant:9");
    }

    @Test
    void redisFailureFallsBackToLocalCache() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        Environment environment = mock(Environment.class);
        when(environment.getProperty("app.redis.enabled", Boolean.class, false)).thenReturn(true);
        when(redis.opsForValue()).thenThrow(new IllegalStateException("redis unavailable"));
        AccessStateCache cache = new AccessStateCache(redis, environment);
        AtomicInteger loads = new AtomicInteger();

        assertEquals(7L, cache.getLong("auth-version:1:2", () -> { loads.incrementAndGet(); return 7L; }));
        assertEquals(7L, cache.getLong("auth-version:1:2", () -> { loads.incrementAndGet(); return 8L; }));
        assertEquals(1, loads.get());
    }
}
