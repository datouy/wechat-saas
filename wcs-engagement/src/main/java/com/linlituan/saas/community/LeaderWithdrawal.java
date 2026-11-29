package com.linlituan.saas.community;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_leader_withdrawals")
@Getter @Setter @NoArgsConstructor
public class LeaderWithdrawal {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long leaderId;
    @Column(nullable = false) private Long memberId;
    @Column(nullable = false) private Long amountCent;
    @Column(nullable = false, length = 80) private String accountName;
    @Column(nullable = false, length = 120) private String accountNo;
    @Column(length = 120) private String bankName;
    @Column(nullable = false, length = 24) private String status = "REQUESTED";
    @Column(length = 300) private String reviewNote;
    private Long reviewedBy;
    private Instant reviewedAt;
    private Instant paidAt;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
}
