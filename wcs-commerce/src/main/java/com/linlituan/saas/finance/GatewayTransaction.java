package com.linlituan.saas.finance;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_gateway_transactions")
@Getter @Setter @NoArgsConstructor
public class GatewayTransaction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long orderId;
    @Column(nullable = false, length = 40) private String orderNo;
    @Column(nullable = false, length = 80) private String transactionNo;
    @Column(length = 120) private String externalTransactionId;
    @Column(nullable = false, length = 24) private String channel;
    @Column(nullable = false, length = 16) private String direction;
    @Column(nullable = false) private Long amountCent;
    @Column(nullable = false, length = 24) private String status;
    @Column(nullable = false) private Instant occurredAt = Instant.now();
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
}
