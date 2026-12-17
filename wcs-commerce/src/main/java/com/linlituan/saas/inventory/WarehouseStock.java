package com.linlituan.saas.inventory;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.Filter;
import com.linlituan.saas.tenant.TenantScoped;

import java.time.Instant;

@Entity
@Table(name = "saas_warehouse_stocks")
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
@Getter
@Setter
@NoArgsConstructor
public class WarehouseStock implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long warehouseId;
    @Column(nullable = false)
    private Long skuId;
    @Column(nullable = false)
    private Integer stock = 0;
    @Column(nullable = false)
    private Integer lockedStock = 0;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
