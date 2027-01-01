package com.linlituan.saas.content;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_assets")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class Asset implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false, length = 120)
    private String assetKey;
    @Column(nullable = false, length = 255)
    private String originalName;
    @Column(nullable = false, length = 100)
    private String mimeType;
    @Column(nullable = false)
    private Long sizeBytes;
    @Column(nullable = false, length = 24)
    private String provider;
    @Column(nullable = false, length = 500)
    private String url;
    @Column(nullable = false, length = 16)
    private String visibility = "PUBLIC";
    private Long memberId;
    private Long createdBy;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
