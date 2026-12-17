package com.linlituan.saas.promotion.seckill;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.promotion.MarketingActivity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class SeckillRedisService {
    private static final Logger log = LoggerFactory.getLogger(SeckillRedisService.class);
    private static final DefaultRedisScript<Long> RESERVE_SCRIPT = new DefaultRedisScript<>("""
            local stock = tonumber(redis.call('GET', KEYS[1]) or '-1')
            if stock < 0 then return -1 end
            if redis.call('EXISTS', KEYS[3]) == 1 then return stock end
            local quantity = tonumber(ARGV[1])
            if stock < quantity then return -2 end
            local used = tonumber(redis.call('GET', KEYS[2]) or '0')
            local limit = tonumber(ARGV[2])
            if used + quantity > limit then return -3 end
            redis.call('DECRBY', KEYS[1], quantity)
            redis.call('INCRBY', KEYS[2], quantity)
            redis.call('EXPIRE', KEYS[2], ARGV[3])
            redis.call('SET', KEYS[3], '1', 'EX', ARGV[3])
            return stock - quantity
            """, Long.class);
    private static final DefaultRedisScript<Long> RESTORE_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('DEL', KEYS[3]) == 0 then return 0 end
            if redis.call('EXISTS', KEYS[1]) == 1 then
              redis.call('INCRBY', KEYS[1], ARGV[1])
            end
            if redis.call('EXISTS', KEYS[2]) == 1 then
              local next = redis.call('DECRBY', KEYS[2], ARGV[1])
              if next < 0 then redis.call('SET', KEYS[2], 0) end
            end
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final boolean enabled;

    public SeckillRedisService(StringRedisTemplate redis, Environment environment) {
        this.redis = redis;
        this.enabled = environment.getProperty("app.redis.enabled", Boolean.class, false);
    }

    public boolean enabled() {
        return enabled;
    }

    public ReserveResult reserve(Long tenantId, MarketingActivity activity, Long memberId, Long requestId, int quantity) {
        if (!enabled) return new ReserveResult(true, -1L);
        ReserveResult result = executeReserve(tenantId, activity, memberId, requestId, quantity);
        if (result.code() == -1) {
            refresh(activity);
            result = executeReserve(tenantId, activity, memberId, requestId, quantity);
        }
        if (result.code() == -2) {
            throw new ApiException(HttpStatus.CONFLICT, "SECKILL_STOCK", "秒杀商品已抢完");
        }
        if (result.code() == -3) {
            throw new ApiException(HttpStatus.CONFLICT, "SECKILL_LIMIT", "已达到该活动限购数量");
        }
        if (!result.accepted()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SECKILL_QUEUE", "秒杀服务暂不可用，请稍后重试");
        }
        return result;
    }

    public void refresh(MarketingActivity activity) {
        if (!enabled || activity == null) return;
        String key = stockKey(activity.getTenantId(), activity.getId());
        try {
            if (!Boolean.TRUE.equals(activity.getEnabled())
                    || !activity.getStartAt().isBefore(Instant.now())
                    || !activity.getEndAt().isAfter(Instant.now())) {
                redis.delete(key);
                return;
            }
            long available = Math.max(0, activity.getStock() - activity.getUsedStock());
            redis.opsForValue().set(key, String.valueOf(available), ttl(activity.getEndAt()));
        } catch (Exception ex) {
            log.warn("Unable to warm seckill stock for activity {}: {}", activity.getId(), ex.getMessage());
        }
    }

    public void warmIfAbsent(MarketingActivity activity) {
        if (!enabled || activity == null) return;
        try {
            String key = stockKey(activity.getTenantId(), activity.getId());
            if (Boolean.FALSE.equals(redis.hasKey(key))) refresh(activity);
        } catch (Exception ex) {
            log.warn("Unable to check seckill stock for activity {}: {}", activity.getId(), ex.getMessage());
        }
    }

    public boolean restore(Long tenantId, Long activityId, Long memberId, Long requestId, int quantity) {
        if (!enabled || activityId == null || quantity <= 0 || requestId == null) return true;
        try {
            Long restored = redis.execute(RESTORE_SCRIPT, List.of(stockKey(tenantId, activityId),
                    memberKey(tenantId, activityId, memberId), requestKey(tenantId, activityId, requestId)),
                    String.valueOf(quantity));
            return restored != null && restored == 1L;
        } catch (Exception ex) {
            log.warn("Unable to restore seckill reservation {}:{}: {}", activityId, memberId, ex.getMessage());
            return false;
        }
    }

    private ReserveResult executeReserve(Long tenantId, MarketingActivity activity,
                                         Long memberId, Long requestId, int quantity) {
        try {
            Long remaining = redis.execute(RESERVE_SCRIPT,
                    List.of(stockKey(tenantId, activity.getId()),
                            memberKey(tenantId, activity.getId(), memberId), requestKey(tenantId, activity.getId(), requestId)),
                    String.valueOf(quantity), String.valueOf(activity.getPerMember()),
                    String.valueOf(ttl(activity.getEndAt()).toSeconds()));
            long code = remaining == null ? -1 : remaining;
            return new ReserveResult(code >= 0, code);
        } catch (Exception ex) {
            log.error("Redis seckill reservation failed: {}", ex.getMessage());
            // A failed connection has an unknown outcome. Return the durable request
            // and let the request-key reconciliation make this operation idempotent.
            return new ReserveResult(true, -9);
        }
    }

    private Duration ttl(Instant endAt) {
        Duration duration = Duration.between(Instant.now(), endAt).plusDays(1);
        return duration.isNegative() || duration.isZero() ? Duration.ofHours(1) : duration;
    }

    private String stockKey(Long tenantId, Long activityId) {
        return "wcs:seckill:stock:" + tenantId + ":" + activityId;
    }

    private String memberKey(Long tenantId, Long activityId, Long memberId) {
        return "wcs:seckill:member:" + tenantId + ":" + activityId + ":" + memberId;
    }

    private String requestKey(Long tenantId, Long activityId, Long requestId) {
        return "wcs:seckill:request:" + tenantId + ":" + activityId + ":" + requestId;
    }

    public record ReserveResult(boolean accepted, long code) {
    }
}
