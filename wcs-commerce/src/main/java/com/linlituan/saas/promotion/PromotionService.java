package com.linlituan.saas.promotion;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.product.ProductSkuRepository;
import com.linlituan.saas.promotion.seckill.SeckillRedisService;
import com.linlituan.saas.promotion.seckill.SeckillOrderRequestRepository;
import com.linlituan.saas.risk.RiskControlService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class PromotionService {
    private final SeckillOrderRequestRepository seckillRequests;
    private final MarketingActivityRepository activities;
    private final FullReductionRuleRepository reductions;
    private final BargainParticipationRepository participations;
    private final BargainHelperRepository helpers;
    private final OrderRepository orders;
    private final ProductSkuRepository skus;
    private final SeckillRedisService seckillRedis;
    private final ObjectMapper objectMapper;
    private final RiskControlService risk;

    public PromotionService(MarketingActivityRepository activities,
                            FullReductionRuleRepository reductions,
                            BargainParticipationRepository participations,
                            BargainHelperRepository helpers, OrderRepository orders,
                            ProductSkuRepository skus, SeckillRedisService seckillRedis,
                            SeckillOrderRequestRepository seckillRequests,
                            ObjectMapper objectMapper, RiskControlService risk) {
        this.activities = activities;
        this.reductions = reductions;
        this.participations = participations;
        this.helpers = helpers;
        this.orders = orders;
        this.skus = skus;
        this.seckillRedis = seckillRedis;
        this.seckillRequests = seckillRequests;
        this.objectMapper = objectMapper;
        this.risk = risk;
    }

    public List<MarketingActivity> active(Long tenantId) {
        Instant now = Instant.now();
        return activities.findByTenantIdAndEnabledTrueAndStartAtBeforeAndEndAtAfterOrderByEndAtAsc(
                tenantId, now, now);
    }

    public List<MarketingActivity> adminList(Long tenantId) {
        return activities.findByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    @Transactional
    public MarketingActivity saveActivity(Long tenantId, Long id, ActivityRequest request) {
        if (request == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "活动内容不能为空");
        MarketingActivity activity = id == null ? new MarketingActivity() : activities.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACTIVITY_NOT_FOUND", "营销活动不存在"));
        if (request.title() == null || request.title().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请输入活动名称");
        }
        if (request.productId() == null || request.skuId() == null || request.priceCent() == null
                || request.priceCent() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ACTIVITY_PRODUCT", "请选择商品规格并设置活动价");
        }
        if (request.startAt() == null || request.endAt() == null || !request.endAt().isAfter(request.startAt())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ACTIVITY_TIME", "活动结束时间必须晚于开始时间");
        }
        skus.findByIdAndTenantIdAndProductId(request.skuId(), tenantId, request.productId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ACTIVITY_SKU", "活动商品规格不存在"));
        activity.setTenantId(tenantId);
        activity.setActivityType(normalizeType(request.activityType()));
        activity.setTitle(request.title().trim());
        activity.setProductId(request.productId());
        activity.setSkuId(request.skuId());
        activity.setPriceCent(request.priceCent());
        activity.setStock(Math.max(0, request.stock() == null ? 0 : request.stock()));
        activity.setPerMember(Math.max(1, request.perMember() == null ? 1 : request.perMember()));
        activity.setStartAt(request.startAt());
        activity.setEndAt(request.endAt());
        activity.setCostCent(Math.max(0, request.costCent() == null ? 0L : request.costCent()));
        activity.setConfigJson(write(request.config()));
        activity.setEnabled(request.enabled() == null || request.enabled());
        MarketingActivity saved = activities.save(activity);
        seckillRedis.refresh(saved);
        return saved;
    }

    public List<FullReductionRule> reductions(Long tenantId) {
        return reductions.findByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    public List<FullReductionRule> activeReductions(Long tenantId) {
        Instant now = Instant.now();
        return reductions.findByTenantIdAndEnabledTrueAndStartAtBeforeAndEndAtAfter(tenantId, now, now);
    }

    @Transactional
    public FullReductionRule saveReduction(Long tenantId, Long id, ReductionRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请输入满减规则名称");
        }
        if (request.thresholdCent() == null || request.thresholdCent() <= 0
                || request.discountCent() == null || request.discountCent() <= 0
                || request.discountCent() >= request.thresholdCent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REDUCTION_AMOUNT", "满减门槛和优惠金额无效");
        }
        if (request.startAt() == null || request.endAt() == null || !request.endAt().isAfter(request.startAt())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REDUCTION_TIME", "满减结束时间必须晚于开始时间");
        }
        FullReductionRule rule = new FullReductionRule();
        if (id != null) rule = reductions.findById(id)
                .filter(item -> item.getTenantId().equals(tenantId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RULE_NOT_FOUND", "满减规则不存在"));
        rule.setTenantId(tenantId);
        rule.setTitle(request.title().trim());
        rule.setThresholdCent(request.thresholdCent());
        rule.setDiscountCent(request.discountCent());
        rule.setStartAt(request.startAt());
        rule.setEndAt(request.endAt());
        rule.setEnabled(request.enabled() == null || request.enabled());
        return reductions.save(rule);
    }

    public PromotionQuote quote(Long tenantId, Long memberId, Long productId, Long skuId) {
        return quote(tenantId, memberId, productId, skuId, false);
    }

    public PromotionQuote quote(Long tenantId, Long memberId, Long productId, Long skuId,
                                boolean allowSeckill) {
        Instant now = Instant.now();
        List<MarketingActivity> candidates = active(tenantId).stream()
                .filter(item -> item.getProductId().equals(productId) && item.getSkuId().equals(skuId))
                .filter(item -> allowSeckill || !"SECKILL".equals(item.getActivityType()))
                .filter(item -> item.getStock() > item.getUsedStock())
                .filter(item -> orders.countByTenantIdAndMemberIdAndMarketingActivityIdAndStatusNotIn(
                        tenantId, memberId, item.getId(), List.of("CANCELLED", "REFUNDED")) < item.getPerMember())
                .toList();
        for (MarketingActivity activity : candidates) {
            if ("BARGAIN".equals(activity.getActivityType())) {
                BargainParticipation participation = participations
                        .findByTenantIdAndActivityIdAndMemberId(tenantId, activity.getId(), memberId).orElse(null);
                if (participation == null || !"ACTIVE".equals(participation.getStatus())) continue;
                return new PromotionQuote(activity.getId(), activity.getActivityType(), "BARGAIN",
                        participation.getCurrentPriceCent(), false);
            }
            return new PromotionQuote(activity.getId(), activity.getActivityType(), activity.getActivityType(),
                    activity.getPriceCent(), true);
        }
        return null;
    }

    @Transactional
    public void reserve(Long tenantId, PromotionQuote quote, int quantity) {
        if (quote == null || !quote.stockControlled()) return;
        MarketingActivity activity = activities.findByIdAndTenantIdAndEnabledTrue(quote.activityId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "ACTIVITY_CLOSED", "营销活动已结束"));
        Instant now = Instant.now();
        if (!activity.getStartAt().isBefore(now) || !activity.getEndAt().isAfter(now)) {
            throw new ApiException(HttpStatus.CONFLICT, "ACTIVITY_CLOSED", "营销活动未开始或已结束");
        }
        if (activity.getUsedStock() + quantity > activity.getStock()) {
            throw new ApiException(HttpStatus.CONFLICT, "ACTIVITY_STOCK", "活动库存不足");
        }
        activity.setUsedStock(activity.getUsedStock() + quantity);
        activities.save(activity);
    }

    @Transactional
    public void release(Long tenantId, String type, Long activityId, Long memberId, Long orderId, int quantity) {
        if (activityId == null || !("SECKILL".equals(type) || "PRESALE".equals(type))) return;
        activities.findByIdAndTenantIdForUpdate(activityId, tenantId).ifPresent(activity -> {
            activity.setUsedStock(Math.max(0, activity.getUsedStock() - quantity));
            activities.save(activity);
            if ("SECKILL".equals(type) && orderId != null) {
                seckillRequests.findByTenantIdAndOrderIdAndActivityId(tenantId, orderId, activityId)
                        .ifPresent(request -> {
                            if (request.getRedisRestored()) return;
                            boolean restored = seckillRedis.restore(tenantId, activityId, request.getMemberId(),
                                    request.getId(), request.getQuantity());
                            if (!restored) throw new IllegalStateException("秒杀 Redis 库存回补失败，请重试订单补偿");
                            request.setRedisRestored(true);
                            seckillRequests.save(request);
                        });
            }
        });
    }

    public FullReductionResult bestReduction(Long tenantId, long goodsAmount) {
        Instant now = Instant.now();
        FullReductionRule rule = reductions.findByTenantIdAndEnabledTrueAndStartAtBeforeAndEndAtAfter(
                        tenantId, now, now).stream()
                .filter(item -> goodsAmount >= item.getThresholdCent())
                .max(java.util.Comparator.comparing(FullReductionRule::getDiscountCent)).orElse(null);
        return rule == null ? null : new FullReductionResult(rule.getId(), rule.getTitle(), rule.getDiscountCent());
    }

    @Transactional
    public BargainParticipation startBargain(Long tenantId, Long memberId, Long activityId) {
        risk.check(tenantId, memberId, "BARGAIN_HELP", "MARKETING_ACTIVITY", String.valueOf(activityId));
        MarketingActivity activity = requireActive(tenantId, activityId, "BARGAIN");
        return participations.findByTenantIdAndActivityIdAndMemberId(tenantId, activityId, memberId)
                .orElseGet(() -> {
                    BargainParticipation item = new BargainParticipation();
                    item.setTenantId(tenantId);
                    item.setActivityId(activityId);
                    item.setMemberId(memberId);
                    item.setCurrentPriceCent(activity.getPriceCent());
                    return participations.save(item);
                });
    }

    @Transactional
    public BargainParticipation help(Long tenantId, Long participationId, Long helperMemberId) {
        risk.check(tenantId, helperMemberId, "BARGAIN_HELP", "BARGAIN", String.valueOf(participationId));
        BargainParticipation participation = participations.findByIdAndTenantId(participationId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "BARGAIN_NOT_FOUND", "砍价记录不存在"));
        MarketingActivity activity = requireActive(tenantId, participation.getActivityId(), "BARGAIN");
        if (participation.getMemberId().equals(helperMemberId) ||
                helpers.existsByParticipationIdAndMemberId(participationId, helperMemberId)) {
            throw new ApiException(HttpStatus.CONFLICT, "BARGAIN_HELPER", "不能重复帮砍");
        }
        long discount = configLong(activity.getConfigJson(), "stepDiscountCent", 100L);
        long minimum = configLong(activity.getConfigJson(), "minPriceCent", Math.max(1, activity.getPriceCent() / 2));
        long next = Math.max(minimum, participation.getCurrentPriceCent() - discount);
        BargainHelper helper = new BargainHelper();
        helper.setTenantId(tenantId);
        helper.setParticipationId(participationId);
        helper.setMemberId(helperMemberId);
        helper.setDiscountCent(participation.getCurrentPriceCent() - next);
        helpers.save(helper);
        participation.setCurrentPriceCent(next);
        participation.setHelperCount(participation.getHelperCount() + 1);
        return participations.save(participation);
    }

    private MarketingActivity requireActive(Long tenantId, Long id, String type) {
        return activities.findByIdAndTenantIdAndEnabledTrue(id, tenantId)
                .filter(item -> type.equals(item.getActivityType()))
                .filter(item -> item.getStartAt().isBefore(Instant.now()) && item.getEndAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "ACTIVITY_CLOSED", "活动未开始或已结束"));
    }

    private String normalizeType(String type) {
        String value = type == null ? "" : type.toUpperCase();
        if (!java.util.Set.of("SECKILL", "PRESALE", "BARGAIN").contains(value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ACTIVITY_TYPE", "活动类型无效");
        }
        return value;
    }

    private long configLong(String json, String key, long defaultValue) {
        try { return objectMapper.readTree(json).path(key).asLong(defaultValue); }
        catch (Exception ex) { return defaultValue; }
    }

    private String write(Object value) {
        try { return objectMapper.writeValueAsString(value == null ? Map.of() : value); }
        catch (Exception ex) { return "{}"; }
    }

    public record ActivityRequest(String activityType, String title, Long productId, Long skuId,
                                  Long priceCent, Integer stock, Integer perMember, Instant startAt,
                                  Instant endAt, Long costCent, Map<String, Object> config,
                                  Boolean enabled) { }
    public record ReductionRequest(String title, Long thresholdCent, Long discountCent,
                                   Instant startAt, Instant endAt, Boolean enabled) { }
    public record PromotionQuote(Long activityId, String activityType, String displayType,
                                 Long priceCent, boolean stockControlled) { }
    public record FullReductionResult(Long ruleId, String title, Long discountCent) { }
}
