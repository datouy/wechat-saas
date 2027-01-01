package com.linlituan.saas.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import com.linlituan.saas.tenant.TenantScoped;

import java.time.Instant;

@Entity
@Table(name = "saas_order_refunds")
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
@Getter
@Setter
@NoArgsConstructor
public class OrderRefund implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false, length = 40)
    private String orderNo;

    @Column(nullable = false, length = 48)
    private String refundNo;

    @Column(nullable = false)
    private Long amountCent;

    // Null means the caller requested the remaining refundable amount.
    private Long requestedAmountCent;

    @Column(nullable = false, length = 200)
    private String reason;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(length = 500)
    private String errorMessage;

    @Column(length = 96)
    private String idempotencyKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private Instant submittingAt;

    @Column(nullable = false)
    private boolean compensation = false;

    /** Null means derive from delivery and fulfilment state. */
    private Boolean restoreStock;

    @Column(name = "completed_at")
    private java.time.Instant completedAt;
}

