package com.linlituan.saas.aftersale;

import com.linlituan.saas.tenant.TenantScoped;
import com.linlituan.saas.security.SensitiveStringConverter;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_after_sales")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class AfterSale implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long orderId;
    @Column(nullable = false)
    private Long memberId;
    private Long orderItemId;
    @Column(name = "request_type", nullable = false, length = 24)
    private String type;
    @Convert(converter = SensitiveStringConverter.class)
    @Column(nullable = false, length = 1200)
    private String reason;
    @Column(columnDefinition = "TEXT")
    private String evidenceJson;
    private Long desiredAmountCent;
    @Column(nullable = false, length = 24)
    private String status = "PENDING";
    @Convert(converter = SensitiveStringConverter.class)
    @Column(length = 2000)
    private String handleNote;
    private Long handledBy;
    private Instant handledAt;
    private Instant slaDeadline;
    @Column(length = 50)
    private String returnCompany;
    @Column(length = 64)
    private String returnTrackingNo;
    private Instant returnedAt;
    private Instant receivedAt;
    private Long receivedBy;
    @Column(length = 50)
    private String exchangeCompany;
    @Column(length = 64)
    private String exchangeTrackingNo;
    private Instant exchangeShippedAt;
    private Instant exchangedAt;
    @Column(nullable = false)
    private Boolean slaBreached = false;
    @Column(length = 48)
    private String refundNo;
    @Column(length = 24)
    private String refundStatus;
    @Column(nullable = false)
    private Long refundAmountCent = 0L;
    @jakarta.persistence.Transient
    private String refundError;
    private Boolean restoreStock;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
