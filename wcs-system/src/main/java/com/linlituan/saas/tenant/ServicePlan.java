package com.linlituan.saas.tenant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_service_plans")
@Getter @Setter @NoArgsConstructor
public class ServicePlan {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 48)
    private String code;
    @Column(nullable = false, length = 80)
    private String name;
    @Column(length = 500)
    private String description;
    @Column(nullable = false)
    private Long priceCent = 0L;
    @Column(nullable = false)
    private Integer billingMonths = 1;
    @Column(nullable = false)
    private Integer trialDays = 14;
    @Column(nullable = false)
    private Integer graceDays = 7;
    @Column(nullable = false)
    private Integer maxMembers = 10_000;
    @Column(nullable = false)
    private Integer maxProducts = 2_000;
    @Column(nullable = false)
    private Integer maxStaff = 20;
    @Column(nullable = false)
    private Integer maxStores = 1;
    @Column(nullable = false)
    private Integer maxStorageMb = 2_048;
    @Column(nullable = false)
    private Boolean active = true;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
