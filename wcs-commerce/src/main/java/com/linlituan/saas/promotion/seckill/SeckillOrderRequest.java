package com.linlituan.saas.promotion.seckill;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_seckill_order_requests")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class SeckillOrderRequest implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long memberId;
    @Column(nullable = false)
    private Long activityId;
    @Column(nullable = false, unique = true, length = 48)
    private String requestNo;
    @Column(nullable = false, length = 96)
    private String idempotencyKey;
    @Column(nullable = false)
    private Long productId;
    @Column(nullable = false)
    private Long skuId;
    @Column(nullable = false)
    private Integer quantity;
    @Column(nullable = false, length = 24)
    private String deliveryType;
    private Long pickupPointId;
    private Long addressId;
    private Long couponId;
    @Column(length = 200)
    private String remark;
    @Column(nullable = false, length = 24)
    private String status = "REQUESTED";
    private Long orderId;
    @Column(nullable = false) private Boolean redisRestored = false;
    private Instant processingStartedAt;
    @Column(nullable = false) private Integer attempts = 0;
    @Column(length = 500)
    private String errorMessage;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
