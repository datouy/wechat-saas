package com.linlituan.saas.promotion;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_marketing_activities")
@Getter @Setter @NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class MarketingActivity implements TenantScoped {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false, length = 24) private String activityType;
    @Column(nullable = false, length = 100) private String title;
    @Column(nullable = false) private Long productId;
    @Column(nullable = false) private Long skuId;
    @Column(nullable = false) private Long priceCent;
    @Column(nullable = false) private Integer stock = 0;
    @Column(nullable = false) private Integer usedStock = 0;
    @Column(nullable = false) private Integer perMember = 1;
    @Column(nullable = false) private Instant startAt;
    @Column(nullable = false) private Instant endAt;
    @Column(nullable = false) private Long costCent = 0L;
    @Column(columnDefinition = "TEXT") private String configJson = "{}";
    @Column(nullable = false) private Boolean enabled = true;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
}
