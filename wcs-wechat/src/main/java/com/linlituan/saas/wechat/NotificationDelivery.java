package com.linlituan.saas.wechat;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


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
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class NotificationDelivery implements TenantScoped {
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
    @Column(length = 120)
    private String idempotencyKey;
    private Instant sentAt;
    private Instant nextAttemptAt;
    @Column(length = 64) private String claimOwner;
    private Instant claimedAt;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
