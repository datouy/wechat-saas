package com.linlituan.saas.wechat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.common.NotificationRequested;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.member.PrivacyConsentService;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class NotificationCenterService {
    private static final Set<String> CHANNELS = Set.of("IN_APP", "WECHAT", "SMS");
    private final UnifiedNotificationRepository notifications;
    private final NotificationDeliveryRepository deliveries;
    private final MemberRepository members;
    private final PrivacyConsentService privacy;
    private final ObjectMapper objectMapper;

    public NotificationCenterService(UnifiedNotificationRepository notifications,
                                     NotificationDeliveryRepository deliveries,
                                     MemberRepository members, PrivacyConsentService privacy,
                                     ObjectMapper objectMapper) {
        this.notifications = notifications;
        this.deliveries = deliveries;
        this.members = members;
        this.privacy = privacy;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public NotificationView send(NotificationRequested request) {
        if (request == null || request.memberId() == null || request.title() == null
                || request.title().isBlank() || request.content() == null || request.content().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NOTIFICATION_REQUIRED", "消息内容不完整");
        }
        members.findByIdAndTenantId(request.memberId(), request.tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        if (request.marketing() && !privacy.allows(request.tenantId(), request.memberId(), "marketing")) {
            throw new ApiException(HttpStatus.FORBIDDEN, "MARKETING_CONSENT", "会员未同意接收营销消息");
        }
        UnifiedNotification notification = new UnifiedNotification();
        notification.setTenantId(request.tenantId());
        notification.setMemberId(request.memberId());
        notification.setEventCode(value(request.eventCode(), "system"));
        notification.setTitle(trim(request.title(), 120));
        notification.setContent(trim(request.content(), 1000));
        notification.setPagePath(trim(request.pagePath(), 200));
        notification.setStatus("UNREAD");
        notification = notifications.save(notification);
        Set<String> channels = request.channels() == null || request.channels().isEmpty()
                ? Set.of("IN_APP") : new LinkedHashSet<>(request.channels());
        for (String raw : channels) {
            String channel = raw == null ? "" : raw.toUpperCase();
            if (!CHANNELS.contains(channel)) continue;
            NotificationDelivery delivery = new NotificationDelivery();
            delivery.setTenantId(request.tenantId());
            delivery.setNotificationId(notification.getId());
            delivery.setChannel(channel);
            delivery.setPayloadJson(payload(notification));
            delivery.setIdempotencyKey("notification-" + notification.getId() + "-" + channel);
            if ("IN_APP".equals(channel)) {
                delivery.setStatus("SENT");
                delivery.setSentAt(Instant.now());
            } else {
                delivery.setStatus("PENDING");
            }
            deliveries.save(delivery);
        }
        return view(notification);
    }

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onNotificationRequested(NotificationRequested event) {
        send(event);
    }

    public List<NotificationView> mine(Long tenantId, Long memberId) {
        return notifications.findTop100ByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId).stream()
                .map(this::view).toList();
    }

    public List<NotificationView> adminList(Long tenantId) {
        return notifications.findTop100ByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::view).toList();
    }

    public long unread(Long tenantId, Long memberId) {
        return notifications.countByTenantIdAndMemberIdAndStatus(tenantId, memberId, "UNREAD");
    }

    @Transactional
    public NotificationView read(Long tenantId, Long memberId, Long id) {
        UnifiedNotification notification = notifications.findByIdAndTenantIdAndMemberId(id, tenantId, memberId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", "消息不存在"));
        notification.setStatus("READ");
        notification.setReadAt(Instant.now());
        return view(notifications.save(notification));
    }

    @Transactional
    public void readAll(Long tenantId, Long memberId) {
        // The list endpoints return only the newest 100 rows, but "read all" must cover every
        // unread row. A bounded select left older notifications unread forever.
        notifications.markAllRead(tenantId, memberId, Instant.now());
    }

    public List<DeliveryView> deliveries(Long tenantId) {
        return deliveries.findTop100ByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(DeliveryView::from).toList();
    }

    private NotificationView view(UnifiedNotification item) {
        List<DeliveryView> rows = deliveries.findByNotificationIdOrderByCreatedAtAsc(item.getId()).stream()
                .map(DeliveryView::from).toList();
        return new NotificationView(item.getId(), item.getMemberId(), item.getEventCode(), item.getTitle(),
                item.getContent(), item.getPagePath(), item.getStatus(), item.getReadAt(),
                item.getCreatedAt(), rows);
    }

    private String payload(UnifiedNotification notification) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "thing1", Map.of("value", trim(notification.getTitle(), 20)),
                    "thing2", Map.of("value", trim(notification.getContent(), 20))));
        } catch (Exception ex) {
            return "{}";
        }
    }

    private String value(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String trim(String value, int max) {
        if (value == null) return "";
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }

    public record SendRequest(List<Long> memberIds, String eventCode, String title, String content,
                              String pagePath, List<String> channels, Boolean marketing) { }
    public record NotificationView(Long id, Long memberId, String eventCode, String title, String content,
                                   String pagePath, String status, Instant readAt, Instant createdAt,
                                   List<DeliveryView> deliveries) { }
    public record DeliveryView(Long id, Long notificationId, String channel, String status,
                               Integer attempts, String providerMessageId, String errorMessage,
                               Instant sentAt, Instant createdAt) {
        static DeliveryView from(NotificationDelivery delivery) {
            return new DeliveryView(delivery.getId(), delivery.getNotificationId(), delivery.getChannel(),
                    delivery.getStatus(), delivery.getAttempts(), delivery.getProviderMessageId(),
                    delivery.getErrorMessage(), delivery.getSentAt(), delivery.getCreatedAt());
        }
    }
}
