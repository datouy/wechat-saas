package com.linlituan.saas.product;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_product_reviews")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class ProductReview implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long memberId;
    @Column(nullable = false)
    private Long orderId;
    @Column(nullable = false)
    private Long orderItemId;
    @Column(nullable = false)
    private Long productId;
    private Long skuId;
    @Column(nullable = false)
    private Integer rating;
    @Column(nullable = false, length = 1000)
    private String content;
    @Column(columnDefinition = "TEXT")
    private String imagesJson = "[]";
    @Column(nullable = false, length = 24)
    private String status = "PENDING";
    @Column(length = 500)
    private String merchantReply;
    private Instant repliedAt;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
