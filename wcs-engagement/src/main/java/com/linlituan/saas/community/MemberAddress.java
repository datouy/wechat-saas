package com.linlituan.saas.community;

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
public class MemberAddress {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long memberId;
    @Column(nullable = false, length = 80)
    private String receiverName;
    @Column(nullable = false, length = 32)
    private String phone;
    @Column(length = 40)
    private String province;
    @Column(length = 40)
    private String city;
    @Column(length = 40)
    private String district;
    @Column(nullable = false, length = 255)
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
