package com.linlituan.saas.groupbuy;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_group_buys")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class GroupBuy implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long productId;
    private Long skuId;
    @Column(nullable = false, length = 80)
    private String title;
    @Column(length = 500)
    private String description;
    @Column(length = 500)
    private String coverImageUrl;
    @Column(nullable = false)
    private Long groupPriceCent;
    @Column(nullable = false)
    private Integer minParticipants;
    @Column(nullable = false)
    private Integer maxParticipants;
    @Column(nullable = false)
    private Integer maxPerMember = 1;
    @Column(nullable = false)
    private Integer sessionExpireMinutes = 1440;
    @Column(nullable = false, length = 24)
    private String status;
    @Column(nullable = false)
    private Instant startAt;
    @Column(nullable = false)
    private Instant endAt;
    private Instant successAt;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}

