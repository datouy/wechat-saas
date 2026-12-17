package com.linlituan.saas.risk;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_risk_events")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class RiskEvent implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long memberId;
    @Column(nullable = false, length = 40)
    private String actionCode;
    @Column(length = 40)
    private String subjectType;
    @Column(length = 80)
    private String subjectId;
    @Column(nullable = false, length = 24)
    private String decision;
    @Column(nullable = false)
    private Integer riskScore = 0;
    @Column(length = 300)
    private String reason;
    @Column(columnDefinition = "TEXT")
    private String metadataJson;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
