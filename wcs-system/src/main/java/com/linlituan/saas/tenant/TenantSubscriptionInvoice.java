package com.linlituan.saas.tenant;

import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_subscription_invoices")
@Getter @Setter @NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class TenantSubscriptionInvoice implements TenantScoped {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long subscriptionId;
    @Column(nullable = false, unique = true, length = 64)
    private String invoiceNo;
    @Column(nullable = false, unique = true, length = 120)
    private String renewalKey;
    @Column(nullable = false, length = 48)
    private String planCode;
    @Column(nullable = false)
    private Long amountCent;
    @Column(nullable = false)
    private Integer billingCycles;
    @Column(nullable = false)
    private Instant coverageStart;
    @Column(nullable = false)
    private Instant coverageEnd;
    @Column(nullable = false, length = 24)
    private String status = "ISSUED";
    @Column(length = 160)
    private String invoiceTitle;
    @Column(length = 64)
    private String taxNo;
    @Column(length = 120)
    private String email;
    @Column(length = 500)
    private String downloadUrl;
    @Column(length = 32)
    private String paymentChannel;
    @Column(length = 120)
    private String paymentReference;
    @Column(nullable = false)
    private Instant issuedAt;
    private Instant paidAt;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
