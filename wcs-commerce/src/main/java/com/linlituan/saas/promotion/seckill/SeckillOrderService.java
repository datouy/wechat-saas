package com.linlituan.saas.promotion.seckill;

import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.promotion.MarketingActivity;
import com.linlituan.saas.promotion.MarketingActivityRepository;
import com.linlituan.saas.risk.RiskControlService;
import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class SeckillOrderService {
    private final MarketingActivityRepository activities;
    private final MemberRepository members;
    private final SeckillOrderRequestRepository requests;
    private final SeckillRedisService redis;
    private final RiskControlService risk;
    private final org.springframework.transaction.support.TransactionTemplate transactions;

    public SeckillOrderService(MarketingActivityRepository activities, MemberRepository members,
                               SeckillOrderRequestRepository requests, SeckillRedisService redis,
                               RiskControlService risk, org.springframework.transaction.PlatformTransactionManager transactionManager) {
        this.activities = activities;
        this.members = members;
        this.requests = requests;
        this.redis = redis;
        this.risk = risk;
        this.transactions = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(
                org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public SeckillDtos.RequestView enqueue(Long tenantId, Long memberId, Long activityId,
                                           SeckillDtos.OrderRequest body, String idempotencyKey) {
        if (body == null || body.quantity() == null || body.quantity() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请选择秒杀购买数量");
        }
        // Serialize duplicate submits from one member before reading the idempotency key. The
        // database unique key then becomes a last line of defence instead of a double-click 500.
        members.findByIdAndTenantIdForUpdate(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        risk.check(tenantId, memberId, "SECKILL_ORDER", "MARKETING_ACTIVITY", String.valueOf(activityId));
        MarketingActivity activity = activities.findByIdAndTenantId(activityId, tenantId)
                .filter(item -> "SECKILL".equals(item.getActivityType()))
                .filter(MarketingActivity::getEnabled)
                .filter(item -> item.getStartAt().isBefore(Instant.now()) && item.getEndAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "ACTIVITY_CLOSED", "秒杀活动未开始或已结束"));
        if (body.quantity() > activity.getPerMember()) {
            throw new ApiException(HttpStatus.CONFLICT, "SECKILL_LIMIT", "购买数量超过活动限购");
        }
        String key = normalizeKey(idempotencyKey);
        SeckillOrderRequest existing = requests.findByTenantIdAndMemberIdAndIdempotencyKey(
                tenantId, memberId, key).orElse(null);
        if (existing != null) {
            if (!existing.getActivityId().equals(activityId) || !existing.getQuantity().equals(body.quantity())
                    || !existing.getSkuId().equals(activity.getSkuId())) {
                throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT", "幂等键已用于其他秒杀请求");
            }
            if (!existing.getRedisRestored() && !"FAILED".equals(existing.getStatus())) {
                redis.reserve(tenantId, activity, memberId, existing.getId(), existing.getQuantity());
            }
            return SeckillDtos.RequestView.from(existing);
        }

        SeckillOrderRequest request = new SeckillOrderRequest();
        request.setTenantId(tenantId);
        request.setMemberId(memberId);
        request.setActivityId(activity.getId());
        request.setRequestNo("SK" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase());
        request.setIdempotencyKey(key);
        request.setProductId(activity.getProductId());
        request.setSkuId(activity.getSkuId());
        request.setQuantity(body.quantity());
        request.setDeliveryType(normalizeDelivery(body.deliveryType()));
        request.setPickupPointId(body.pickupPointId());
        request.setAddressId(body.addressId());
        request.setCouponId(body.couponId());
        request.setRemark(trim(body.remark(), 200));
        request.setStatus("REQUESTED");
        request.setRedisRestored(false);
        request = requests.saveAndFlush(request);
        final SeckillOrderRequest durableRequest = request;
        // The request row is durable before Redis is touched. A rollback leaves no
        // reservation; a retry with the same key repeats the request-idempotent script.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try {
                redis.reserve(tenantId, activity, memberId, durableRequest.getId(), durableRequest.getQuantity());
                } catch (RuntimeException ex) {
                    transactions.executeWithoutResult(status -> {
                        SeckillOrderRequest current = requests.findForUpdate(durableRequest.getId()).orElseThrow();
                        current.setStatus("FAILED");
                        current.setErrorMessage(ex.getMessage());
                        current.setRedisRestored(redis.restore(tenantId, activity.getId(), memberId,
                                durableRequest.getId(), durableRequest.getQuantity()));
                        requests.save(current);
                    });
                    throw ex;
                }
            }
        });
        return SeckillDtos.RequestView.from(request);
    }

    public SeckillDtos.RequestView mine(Long tenantId, Long memberId, String requestNo) {
        return requests.findByTenantIdAndMemberIdAndRequestNo(tenantId, memberId, requestNo)
                .map(SeckillDtos.RequestView::from)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SECKILL_REQUEST_NOT_FOUND", "秒杀请求不存在"));
    }

    public List<SeckillDtos.RequestView> list(Long tenantId) {
        return requests.findTop100ByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(SeckillDtos.RequestView::from).toList();
    }

    private String normalizeKey(String value) {
        String key = value == null || value.isBlank()
                ? "seckill-" + UUID.randomUUID().toString().replace("-", "")
                : value.trim();
        if (key.length() > 96) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY", "幂等键过长");
        }
        return key;
    }

    private String normalizeDelivery(String value) {
        String type = value == null || value.isBlank() ? "PICKUP" : value.toUpperCase();
        if (!java.util.Set.of("PICKUP", "HOME").contains(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DELIVERY_TYPE", "配送方式无效");
        }
        return type;
    }

    private String trim(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }
}
