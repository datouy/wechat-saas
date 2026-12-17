package com.linlituan.saas.shipping;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_waybills")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class Waybill implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long orderId;
    @Column(nullable = false, length = 40)
    private String provider;
    @Column(nullable = false, length = 50)
    private String company;
    @Column(nullable = false, length = 96)
    private String waybillNo;
    @Column(nullable = false, length = 24)
    private String status;
    @Column(columnDefinition = "TEXT")
    private String requestJson;
    @Column(columnDefinition = "TEXT")
    private String responseJson;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
