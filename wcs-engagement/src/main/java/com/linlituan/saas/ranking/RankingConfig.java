package com.linlituan.saas.ranking;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_ranking_configs")
@Getter
@Setter
@NoArgsConstructor
public class RankingConfig {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false, length = 24)
    private String rankingType;
    @Column(nullable = false, length = 80)
    private String title;
    @Column(nullable = false)
    private Integer periodDays = 7;
    @Column(nullable = false)
    private Integer limitSize = 10;
    @Column(nullable = false)
    private Boolean enabled = true;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
