package com.linlituan.saas.groupbuy;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_group_buy_sessions")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class GroupBuySession implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long activityId;
    @Column(nullable = false, length = 32)
    private String inviteCode;
    @Column(nullable = false)
    private Long leaderMemberId;
    @Column(nullable = false, length = 24)
    private String status = "OPEN";
    @Column(nullable = false)
    private Integer requiredParticipants;
    @Column(nullable = false)
    private Integer maxParticipants;
    @Column(nullable = false)
    private Instant endAt;
    private Instant successAt;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
