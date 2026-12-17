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
@Table(name = "saas_notification_outbox")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class NotificationOutbox implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    private Long memberId;
    @Column(nullable = false, length = 40)
    private String event;
    @Column(length = 80)
    private String title;
    @Column(length = 128)
    private String templateId;
    @Column(length = 200)
    private String page;
    @Column(columnDefinition = "TEXT")
    private String payloadJson;
    @Column(nullable = false, length = 24)
    private String status;
    @Column(nullable = false)
    private Integer attempts = 0;
    private Instant nextAttemptAt;
    @Column(length = 500)
    private String error;
    @Column(length = 120)
    private String idempotencyKey;
    private Instant sentAt;
    @Column(length = 64) private String claimOwner;
    private Instant claimedAt;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}

