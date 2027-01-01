package com.linlituan.saas.product;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "saas_product_metrics_daily", uniqueConstraints = @UniqueConstraint(
        name = "uk_metric_product_date", columnNames = {"tenant_id", "product_id", "metric_date"}))
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class ProductMetricDaily implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long productId;
    @Column(nullable = false)
    private LocalDate metricDate;
    @Column(nullable = false)
    private Long views = 0L;
    @Column(nullable = false)
    private Long cartAdds = 0L;
    @Column(nullable = false)
    private Long purchases = 0L;
    @Column(nullable = false)
    private Long repurchases = 0L;
    @Column(nullable = false)
    private Long revenueCent = 0L;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
