package com.linlituan.saas.order;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_order_invoices")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class OrderInvoice implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long orderId;
    @Column(nullable = false)
    private Long memberId;
    @Column(nullable = false, length = 24)
    private String invoiceType = "PERSONAL";
    @Column(nullable = false, length = 120)
    private String title;
    @Column(length = 64)
    private String taxNo;
    @Column(length = 120)
    private String email;
    @Column(nullable = false, length = 24)
    private String status = "REQUESTED";
    @Column(length = 64)
    private String invoiceNo;
    @Column(length = 500)
    private String downloadUrl;
    private Instant issuedAt;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
