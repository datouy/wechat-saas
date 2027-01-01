package com.linlituan.saas.community;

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
@Table(name = "saas_member_addresses")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class MemberAddress implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long memberId;
    @Convert(converter = SensitiveStringConverter.class)
    @Column(nullable = false, length = 160)
    private String receiverName;
    @Convert(converter = SensitiveStringConverter.class)
    @Column(nullable = false, length = 128)
    private String phone;
    @Column(length = 40)
    private String province;
    @Column(length = 40)
    private String city;
    @Column(length = 40)
    private String district;
    @Convert(converter = SensitiveStringConverter.class)
    @Column(nullable = false, length = 1024)
    private String detail;
    @Column(nullable = false)
    private Boolean isDefault = false;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
