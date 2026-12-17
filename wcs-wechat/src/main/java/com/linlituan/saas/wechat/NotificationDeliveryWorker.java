package com.linlituan.saas.wechat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class NotificationDeliveryWorker {
    private static final int MAX_ATTEMPTS = 5;
    private final NotificationDeliveryRepository deliveries;
    private final UnifiedNotificationRepository notifications;
    private final MemberRepository members;
    private final WechatGateway wechat;
    private final WechatSubscriptionService subscriptions;
    private final SmsGateway sms;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactions;
    private final String owner = UUID.randomUUID().toString();

    public NotificationDeliveryWorker(NotificationDeliveryRepository deliveries, UnifiedNotificationRepository notifications,
                                      MemberRepository members, WechatGateway wechat, WechatSubscriptionService subscriptions,
                                      SmsGateway sms, ObjectMapper objectMapper, PlatformTransactionManager manager) {
        this.deliveries = deliveries;
        this.notifications = notifications;
        this.members = members;
        this.wechat = wechat;
        this.subscriptions = subscriptions;
        this.sms = sms;
        this.objectMapper = objectMapper;
        this.transactions = new TransactionTemplate(manager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactions.setReadOnly(false);
    }

    @Scheduled(fixedDelayString = "${app.notification.poll-ms:3000}")
    @ScheduledJobLocked(key = "notification-delivery", leaseSeconds = 300)
    public void process() {
        Instant now = Instant.now();
        for (NotificationDelivery item : deliveries.findExpiredClaims(now.minusSeconds(120), PageRequest.of(0, 20))) {
            transactions.executeWithoutResult(status -> {
                // Leave a small margin so database timestamp rounding cannot push the
                // recovered task beyond the snapshot used by findReady below.
                deliveries.releaseExpiredClaim(item.getId(), now.minusSeconds(120), now.minusSeconds(1));
            });
        }
        for (NotificationDelivery item : deliveries.findReady(now, PageRequest.of(0, 50))) processOne(item.getId());
    }

    public void processOne(Long id) {
        NotificationDelivery delivery = transactions.execute(status -> claim(id));
        if (delivery == null) return;
        try {
            String providerId = send(delivery);
            transactions.executeWithoutResult(status -> finish(id, providerId, null, true));
        } catch (Exception ex) {
            transactions.executeWithoutResult(status -> finish(id, null, ex.getMessage(), false));
        }
    }

    private NotificationDelivery claim(Long id) {
        if (deliveries.claim(id, owner, Instant.now()) != 1) return null;
        return deliveries.findById(id).orElse(null);
    }

    private String send(NotificationDelivery delivery) {
        if ("IN_APP".equals(delivery.getChannel())) return "in-app-" + delivery.getId();
        UnifiedNotification notification = notifications.findById(delivery.getNotificationId()).orElseThrow();
        Member member = members.findByIdAndTenantId(notification.getMemberId(), notification.getTenantId()).orElseThrow();
        if ("WECHAT".equals(delivery.getChannel())) {
            Map<String, Object> config = subscriptions.templates(notification.getTenantId()).get(notification.getEventCode());
            if (config == null || String.valueOf(config.getOrDefault("templateId", "")).isBlank()) {
                throw new IllegalStateException("微信订阅模板未配置");
            }
            wechat.sendSubscribeMessage(notification.getTenantId(), member.getOpenid(), String.valueOf(config.get("templateId")),
                    String.valueOf(config.getOrDefault("page", notification.getPagePath() == null ? "" : notification.getPagePath())),
                    read(delivery.getPayloadJson()), delivery.getIdempotencyKey());
            return notification.getEventCode() + "-" + notification.getId();
        }
        if ("SMS".equals(delivery.getChannel())) {
            if (member.getPhone() == null || member.getPhone().isBlank()) throw new IllegalStateException("会员未绑定手机号");
            return sms.send(member.getPhone(), notification.getContent());
        }
        throw new IllegalStateException("未知通知渠道");
    }

    private void finish(Long id, String providerId, String error, boolean successful) {
        NotificationDelivery delivery = deliveries.findById(id).orElse(null);
        if (delivery == null || !owner.equals(delivery.getClaimOwner())) return;
        Instant now = Instant.now();
        int attempts = delivery.getAttempts() + 1;
        String status = successful ? "SENT" : attempts >= MAX_ATTEMPTS ? "DEAD" : "FAILED";
        String message = successful ? null : error == null ? "发送失败" : error.substring(0, Math.min(500, error.length()));
        Instant retryAt = successful || attempts >= MAX_ATTEMPTS ? null
                : now.plusSeconds(30L * (1L << Math.min(attempts, 6)));
        int changed = deliveries.finishClaim(id, owner, status, successful ? providerId : delivery.getProviderMessageId(),
                successful ? now : null, retryAt, message);
        if (changed != 1) throw new IllegalStateException("通知任务租约已失效");
    }

    private Map<String, Object> read(String json) {
        try { return objectMapper.readValue(json == null ? "{}" : json, new TypeReference<>() {}); }
        catch (Exception ex) { return Map.of(); }
    }
}
