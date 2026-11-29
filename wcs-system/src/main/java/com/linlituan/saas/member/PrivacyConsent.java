package com.linlituan.saas.member;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_privacy_consents")
@Getter
@Setter
@NoArgsConstructor
public class PrivacyConsent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long memberId;
    @Column(nullable = false, length = 40)
    private String policyVersion;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String scopesJson;
    @Column(nullable = false, length = 24)
    private String status;
    private Instant grantedAt;
    private Instant revokedAt;
    @Column(length = 64)
    private String ipAddress;
    @Column(length = 300)
    private String userAgent;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
