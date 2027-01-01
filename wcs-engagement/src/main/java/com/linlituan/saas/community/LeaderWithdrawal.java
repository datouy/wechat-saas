package com.linlituan.saas.community;

import com.linlituan.saas.tenant.TenantScoped;
import com.linlituan.saas.security.SensitiveStringConverter;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_leader_withdrawals")
@Getter @Setter @NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class LeaderWithdrawal implements TenantScoped {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long leaderId;
    @Column(nullable = false) private Long memberId;
    @Column(nullable = false) private Long amountCent;
    @Convert(converter = SensitiveStringConverter.class)
    @Column(nullable = false, length = 160) private String accountName;
    @Convert(converter = SensitiveStringConverter.class)
    @Column(nullable = false, length = 256) private String accountNo;
    @Convert(converter = SensitiveStringConverter.class)
    @Column(length = 256) private String bankName;
    @Column(nullable = false, length = 24) private String status = "REQUESTED";
    @Column(length = 300) private String reviewNote;
    private Long reviewedBy;
    private Instant reviewedAt;
    private Instant paidAt;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
}
