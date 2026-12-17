package com.linlituan.saas.community;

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
@Table(name = "saas_commissions")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class Commission implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long orderId;
    @Column(nullable = false, length = 40)
    private String orderNo;
    @Column(nullable = false)
    private Long leaderId;
    @Column(nullable = false)
    private Long pickupPointId;
    @Column(nullable = false)
    private Long amountCent;
    @Column(nullable = false, length = 24)
    private String status = "PENDING";
    private Instant settledAt;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
