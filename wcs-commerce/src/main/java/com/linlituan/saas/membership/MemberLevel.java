package com.linlituan.saas.membership;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_member_levels")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class MemberLevel implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false, length = 60)
    private String name;
    @Column(nullable = false)
    private Long minSpentCent = 0L;
    @Column(nullable = false)
    private Integer minOrders = 0;
    @Column(nullable = false)
    private Integer pointsMultiplierBps = 10000;
    @Column(nullable = false)
    private Integer discountBps = 10000;
    @Column(nullable = false)
    private Boolean freeShipping = false;
    @Column(columnDefinition = "TEXT")
    private String benefitsJson = "[]";
    @Column(nullable = false)
    private Boolean enabled = true;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
