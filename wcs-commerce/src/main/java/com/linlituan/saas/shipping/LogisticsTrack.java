package com.linlituan.saas.shipping;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_logistics_tracks")
@Getter
@Setter
@NoArgsConstructor
public class LogisticsTrack {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long orderId;
    @Column(length = 50)
    private String company;
    @Column(length = 64)
    private String trackingNo;
    @Column(nullable = false)
    private Instant nodeTime = Instant.now();
    @Column(nullable = false, length = 300)
    private String description;
    @Column(length = 24)
    private String status;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
