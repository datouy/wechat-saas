package com.linlituan.saas.wechat;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_notification_deliveries")
@Getter
@Setter
@NoArgsConstructor
public class NotificationDelivery {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long notificationId;
    @Column(nullable = false, length = 24)
    private String channel;
    @Column(nullable = false, length = 24)
    private String status = "PENDING";
    @Column(nullable = false)
    private Integer attempts = 0;
    @Column(columnDefinition = "TEXT")
    private String payloadJson;
    @Column(length = 120)
    private String providerMessageId;
    @Column(length = 500)
    private String errorMessage;
    private Instant sentAt;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
