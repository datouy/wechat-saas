package com.linlituan.saas.groupbuy;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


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

import java.time.Instant;

@Entity
@Table(name = "saas_group_buy_refund_tasks")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class GroupBuyRefundTask implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long sessionId;
    @Column(nullable = false)
    private Long orderId;
    @Column(nullable = false, length = 24)
    private String status = "PENDING";
    @Column(nullable = false)
    private int attempts = 0;
    @Column(nullable = false)
    private Instant nextAttemptAt = Instant.now();
    @Column(length = 500)
    private String lastError;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
