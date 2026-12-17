package com.linlituan.saas.product;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.Filter;
import com.linlituan.saas.tenant.TenantScoped;

import java.time.Instant;

@Entity
@Table(name = "saas_product_skus")
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
@Getter
@Setter
@NoArgsConstructor
public class ProductSku implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long productId;
    @Column(nullable = false, length = 64)
    private String skuCode;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String specJson = "{}";
    @Column(nullable = false, length = 160)
    private String specName = "默认规格";
    @Column(nullable = false)
    private Long priceCent;
    @Column(nullable = false)
    private Long originalPriceCent;
    @Column(nullable = false)
    private Integer stock = 0;
    @Column(nullable = false)
    private Integer sales = 0;
    @Column(length = 500)
    private String imageUrl;
    @Column(nullable = false)
    private Boolean enabled = true;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
