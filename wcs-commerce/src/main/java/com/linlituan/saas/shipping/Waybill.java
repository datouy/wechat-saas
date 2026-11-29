package com.linlituan.saas.shipping;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_waybills")
@Getter
@Setter
@NoArgsConstructor
public class Waybill {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long orderId;
    @Column(nullable = false, length = 40)
    private String provider;
    @Column(nullable = false, length = 50)
    private String company;
    @Column(nullable = false, length = 96)
    private String waybillNo;
    @Column(nullable = false, length = 24)
    private String status;
    @Column(columnDefinition = "TEXT")
    private String requestJson;
    @Column(columnDefinition = "TEXT")
    private String responseJson;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
