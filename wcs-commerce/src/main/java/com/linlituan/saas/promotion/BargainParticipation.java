package com.linlituan.saas.promotion;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;

@Entity
@Table(name = "saas_bargain_participations")
@Getter @Setter @NoArgsConstructor
public class BargainParticipation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long activityId;
    @Column(nullable = false) private Long memberId;
    @Column(nullable = false) private Long currentPriceCent;
    @Column(nullable = false) private Integer helperCount = 0;
    @Column(nullable = false, length = 24) private String status = "ACTIVE";
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
}
