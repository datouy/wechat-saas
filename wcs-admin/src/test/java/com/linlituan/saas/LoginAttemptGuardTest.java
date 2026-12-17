package com.linlituan.saas;

import com.linlituan.saas.auth.LoginAttemptGuard;
import com.linlituan.saas.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginAttemptGuardTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final Environment environment = mock(Environment.class);

    @Test
    void activeRedisLockIsNotSwallowedByFallback() {
        when(environment.getProperty("app.redis.enabled", Boolean.class, false)).thenReturn(true);
        when(redis.hasKey("auth:login:lock:account:test:user")).thenReturn(true);
        LoginAttemptGuard guard = new LoginAttemptGuard(redis, environment);

        ApiException error = assertThrows(ApiException.class,
                () -> guard.assertAllowed("account:test:user", 5, Duration.ofMinutes(15)));

        assertEquals("LOGIN_RATE_LIMITED", error.getCode());
    }

    @Test
    void redisOutageUsesProcessLocalRateLimit() {
        when(environment.getProperty("app.redis.enabled", Boolean.class, false)).thenReturn(true);
        when(redis.hasKey("auth:login:lock:ip:127.0.0.1"))
                .thenThrow(new RedisConnectionFailureException("unavailable"));
        LoginAttemptGuard guard = new LoginAttemptGuard(redis, environment);

        assertDoesNotThrow(() -> guard.assertAllowed("ip:127.0.0.1", 2, Duration.ofMinutes(10)));
        guard.failure("ip:127.0.0.1", 2, Duration.ofMinutes(10));
        guard.failure("ip:127.0.0.1", 2, Duration.ofMinutes(10));

        ApiException error = assertThrows(ApiException.class,
                () -> guard.assertAllowed("ip:127.0.0.1", 2, Duration.ofMinutes(10)));
        assertEquals("LOGIN_RATE_LIMITED", error.getCode());
    }
}
