package com.linlituan.saas.community;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_leaders")
@Getter
@Setter
@NoArgsConstructor
public class Leader {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long memberId;
    @Column(nullable = false)
    private Long communityId;
    @Column(nullable = false)
    private Long pickupPointId;
    @Column(nullable = false)
    private Integer commissionRateBps = 0;
    @Column(nullable = false, length = 24)
    private String status = "ACTIVE";
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
