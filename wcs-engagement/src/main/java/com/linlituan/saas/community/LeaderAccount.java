package com.linlituan.saas.community;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_leader_accounts")
@Getter @Setter @NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class LeaderAccount implements TenantScoped {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long leaderId;
    @Column(nullable = false) private Long pendingCent = 0L;
    @Column(nullable = false) private Long availableCent = 0L;
    @Column(nullable = false) private Long frozenCent = 0L;
    @Column(nullable = false) private Long withdrawnCent = 0L;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
}
