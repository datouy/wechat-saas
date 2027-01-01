package com.linlituan.saas.membership;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_marketing_campaigns")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class MarketingCampaign implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false, length = 80)
    private String name;
    @Column(nullable = false, length = 24)
    private String audienceType;
    private Long levelId;
    private Long tagId;
    @Column(nullable = false)
    private Integer minOrders = 0;
    private Long couponTemplateId;
    @Column(nullable = false, length = 120)
    private String messageTitle;
    @Column(nullable = false, length = 1000)
    private String messageContent;
    @Column(columnDefinition = "TEXT")
    private String channelsJson;
    @Column(nullable = false, length = 24)
    private String status = "DRAFT";
    @Column(nullable = false)
    private Integer recipientCount = 0;
    private Instant sentAt;
    private Long lastMemberId = 0L;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
