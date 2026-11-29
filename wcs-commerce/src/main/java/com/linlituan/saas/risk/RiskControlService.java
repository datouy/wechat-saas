package com.linlituan.saas.risk;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RiskControlService {
    public static final Map<String, Rule> RULES;
    static {
        Map<String, Rule> rules = new LinkedHashMap<>();
        rules.put("COUPON_CLAIM", new Rule("优惠券领取", 20, Duration.ofHours(1)));
        rules.put("BARGAIN_HELP", new Rule("砍价助力", 30, Duration.ofHours(1)));
        rules.put("POINTS_REDEEM", new Rule("积分兑换", 10, Duration.ofHours(1)));
        rules.put("REFUND_REQUEST", new Rule("退款申请", 5, Duration.ofDays(1)));
        rules.put("SECKILL_ORDER", new Rule("秒杀下单", 20, Duration.ofMinutes(1)));
        RULES = Map.copyOf(rules);
    }

    private final RiskEventRepository events;
    private final MemberRepository members;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final boolean redisEnabled;

    public RiskControlService(RiskEventRepository events, MemberRepository members,
                              StringRedisTemplate redis, ObjectMapper objectMapper,
                              Environment environment) {
        this.events = events;
        this.members = members;
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.redisEnabled = environment.getProperty("app.redis.enabled", Boolean.class, false);
    }

    public void check(Long tenantId, Long memberId, String actionCode, String subjectType, String subjectId) {
        Rule rule = RULES.get(actionCode);
        if (rule == null) return;
        Member member = members.findByIdAndTenantId(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        int score = 0;
        StringBuilder reason = new StringBuilder();
        if (member.getCreatedAt() != null && member.getCreatedAt().isAfter(Instant.now().minusSeconds(3600))) {
            score += 30;
            reason.append("账号注册不足1小时；");
        }
        if (member.getPhone() == null || member.getPhone().isBlank()) {
            score += 15;
            reason.append("未绑定手机号；");
        }
        long attempts = increment(tenantId, memberId, actionCode, rule.window());
        if (attempts > rule.limit()) {
            score += 60;
            reason.append("短时间请求超过").append(rule.limit()).append("次；");
        }
        if (score >= 60) {
            record(tenantId, memberId, actionCode, subjectType, subjectId, "BLOCK", score,
                    reason.toString(), Map.of("attempts", attempts, "limit", rule.limit()));
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RISK_BLOCKED", "操作过于频繁，请稍后再试");
        }
    }

    public List<RiskEvent> list(Long tenantId, String decision) {
        return decision == null || decision.isBlank()
                ? events.findTop200ByTenantIdOrderByCreatedAtDesc(tenantId)
                : events.findTop200ByTenantIdAndDecisionOrderByCreatedAtDesc(tenantId, decision.toUpperCase());
    }

    public Map<String, Rule> rules() {
        return RULES;
    }

    private long increment(Long tenantId, Long memberId, String action, Duration window) {
        if (!redisEnabled) return 1;
        try {
            String bucket = String.valueOf(Instant.now().getEpochSecond() / window.toSeconds());
            String key = "wcs:risk:" + tenantId + ":" + memberId + ":" + action + ":" + bucket;
            Long value = redis.opsForValue().increment(key);
            redis.expire(key, window.plusMinutes(1));
            return value == null ? 1 : value;
        } catch (Exception ignored) {
            return 1;
        }
    }

    private void record(Long tenantId, Long memberId, String action, String subjectType,
                        String subjectId, String decision, int score, String reason, Map<String, Object> metadata) {
        RiskEvent event = new RiskEvent();
        event.setTenantId(tenantId);
        event.setMemberId(memberId);
        event.setActionCode(action);
        event.setSubjectType(subjectType);
        event.setSubjectId(subjectId);
        event.setDecision(decision);
        event.setRiskScore(score);
        event.setReason(reason);
        try { event.setMetadataJson(objectMapper.writeValueAsString(metadata)); }
        catch (Exception ex) { event.setMetadataJson("{}"); }
        events.save(event);
    }

    public record Rule(String label, int limit, Duration window) { }
}
