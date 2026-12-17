package com.linlituan.saas.groupbuy;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_group_buy_session_members")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class GroupBuySessionMember implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long activityId;
    @Column(nullable = false)
    private Long sessionId;
    @Column(nullable = false)
    private Long memberId;
    @Column(nullable = false, length = 24)
    private String role;
    private Long orderId;
    @Column(length = 40)
    private String orderNo;
    @Column(nullable = false, length = 24)
    private String paymentStatus = "PENDING";
    @CreationTimestamp
    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;
    private Instant paidAt;
    private Instant refundedAt;
}
