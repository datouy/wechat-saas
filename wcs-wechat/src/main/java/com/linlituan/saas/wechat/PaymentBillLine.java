package com.linlituan.saas.wechat;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "saas_payment_bill_lines")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class PaymentBillLine implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private LocalDate billDate;
    @Column(length = 100)
    private String transactionId;
    @Column(nullable = false, length = 64)
    private String orderNo;
    @Column(length = 40)
    private String tradeState;
    @Column(nullable = false)
    private Long amountCent = 0L;
    @Column(nullable = false)
    private Long refundCent = 0L;
    @Column(length = 32)
    private String channel;
    @Column(columnDefinition = "TEXT")
    private String rawJson;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
