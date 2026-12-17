package com.linlituan.saas.tenant;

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
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

import java.time.Instant;

@Entity
@Table(name = "saas_tenants")
@FilterDef(name = "tenantBoundary", parameters = @ParamDef(name = "tenantId", type = Long.class))
@Getter
@Setter
@NoArgsConstructor
public class Tenant {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 48)
    private String code;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, length = 24)
    private String status = "ACTIVE";

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(nullable = false, length = 32)
    private String planCode = "STANDARD";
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

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

