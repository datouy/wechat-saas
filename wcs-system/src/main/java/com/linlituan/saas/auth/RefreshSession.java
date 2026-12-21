package com.linlituan.saas.auth;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_refresh_sessions")
@Getter @Setter @NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class RefreshSession implements TenantScoped {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 24)
    private String principalType;
    @Column(nullable = false)
    private Long principalId;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false, length = 64)
    private String familyId;
    @Column(nullable = false, unique = true, length = 64)
    private String tokenHash;
    @Column(length = 64)
    private String replacedByHash;
    @Column(length = 120)
    private String clientLabel;
    @Column(length = 64)
    private String ipAddress;
    @Column(length = 512)
    private String userAgent;
    @Column(nullable = false)
    private Long tokenVersion;
    @Column(nullable = false)
    private Instant expiresAt;
    private Instant revokedAt;
    private Instant lastUsedAt;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
