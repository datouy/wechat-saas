package com.linlituan.saas.inventory;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;

@Entity
@Table(name = "saas_inventory_ledgers")
@Getter @Setter @NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class InventoryLedger implements TenantScoped {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long warehouseId;
    @Column(nullable = false) private Long warehouseStockId;
    @Column(nullable = false) private Long productId;
    @Column(nullable = false) private Long skuId;
    @Column(nullable = false, length = 24) private String operation;
    @Column(length = 80) private String referenceNo;
    @Column(nullable = false) private Integer quantity;
    @Column(nullable = false) private Integer beforeStock;
    @Column(nullable = false) private Integer afterStock;
    @Column(nullable = false) private Integer beforeLockedStock;
    @Column(nullable = false) private Integer afterLockedStock;
    @Column(length = 200) private String reason;
    @CreationTimestamp @Column(nullable = false, updatable = false) private Instant createdAt;
}
