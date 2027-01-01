package com.linlituan.saas.member;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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
import org.hibernate.annotations.Filter;
import com.linlituan.saas.tenant.TenantScoped;
import com.linlituan.saas.security.SensitiveStringConverter;

import java.time.Instant;

@Entity
@Table(name = "saas_members")
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
@Getter
@Setter
@NoArgsConstructor
public class Member implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 96)
    private String openid;

    @Column(nullable = false, length = 80)
    private String nickname;

    @Convert(converter = SensitiveStringConverter.class)
    @Column(length = 128)
    private String phone;

    @Column(nullable = false)
    private Long points = 0L;

    @Column(nullable = false)
    private Long totalSpentCent = 0L;

    @Column(nullable = false)
    private Integer orderCount = 0;

    private Long levelId;
    @Column(nullable = false)
    private Long growth = 0L;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    private Instant closedAt;
}

