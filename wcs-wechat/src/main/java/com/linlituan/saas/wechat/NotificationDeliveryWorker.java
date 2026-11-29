package com.linlituan.saas.wechat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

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

    public NotificationDeliveryWorker(NotificationDeliveryRepository deliveries,
                                      UnifiedNotificationRepository notifications,
                                      MemberRepository members, WechatGateway wechat,
                                      WechatSubscriptionService subscriptions, SmsGateway sms,
                                      ObjectMapper objectMapper) {
        this.deliveries = deliveries;
        this.notifications = notifications;
        this.members = members;
        this.wechat = wechat;
        this.subscriptions = subscriptions;
        this.sms = sms;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${app.notification.poll-ms:3000}")
    @Transactional
    public void process() {
        for (NotificationDelivery delivery : deliveries.findTop50ByStatusOrderByCreatedAtAsc("PENDING")) {
            if ("IN_APP".equals(delivery.getChannel())) {
                delivery.setStatus("SENT");
                delivery.setSentAt(Instant.now());
                deliveries.save(delivery);
                continue;
            }
            try {
                UnifiedNotification notification = notifications.findById(delivery.getNotificationId())
                        .orElseThrow(() -> new IllegalStateException("通知不存在"));
                Member member = members.findByIdAndTenantId(notification.getMemberId(), notification.getTenantId())
                        .orElseThrow(() -> new IllegalStateException("会员不存在"));
                String providerId;
                if ("WECHAT".equals(delivery.getChannel())) {
                    Map<String, Map<String, Object>> templateConfig = subscriptions.templates(notification.getTenantId());
                    Map<String, Object> config = templateConfig.get(notification.getEventCode());
                    if (config == null || String.valueOf(config.getOrDefault("templateId", "")).isBlank()) {
                        throw new IllegalStateException("微信订阅模板未配置");
                    }
                    providerId = notification.getEventCode() + "-" + notification.getId();
                    wechat.sendSubscribeMessage(notification.getTenantId(), member.getOpenid(),
                            String.valueOf(config.get("templateId")),
                            String.valueOf(config.getOrDefault("page", value(notification.getPagePath()))),
                            read(delivery.getPayloadJson()));
                } else if ("SMS".equals(delivery.getChannel())) {
                    if (member.getPhone() == null || member.getPhone().isBlank()) {
                        throw new IllegalStateException("会员未绑定手机号");
                    }
                    providerId = sms.send(member.getPhone(), notification.getContent());
                } else {
                    throw new IllegalStateException("未知通知渠道");
                }
                delivery.setStatus("SENT");
                delivery.setProviderMessageId(providerId);
                delivery.setSentAt(Instant.now());
                delivery.setErrorMessage(null);
            } catch (Exception ex) {
                int attempts = delivery.getAttempts() + 1;
                delivery.setAttempts(attempts);
                delivery.setStatus(attempts >= MAX_ATTEMPTS ? "DEAD" : "PENDING");
                delivery.setErrorMessage(ex.getMessage() == null ? "发送失败"
                        : ex.getMessage().substring(0, Math.min(500, ex.getMessage().length())));
            }
            deliveries.save(delivery);
        }
    }

    private Map<String, Object> read(String json) {
        try { return objectMapper.readValue(json == null ? "{}" : json, new TypeReference<>() {}); }
        catch (Exception ex) { return Map.of(); }
    }

    private String value(String value) {
        return value == null ? "" : value;
    }
}
