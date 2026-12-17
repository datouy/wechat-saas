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
@Table(name = "saas_order_inventory_reservations")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class OrderInventoryReservation implements TenantScoped {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private Long tenantId;
    @Column(nullable = false) private Long orderId;
    @Column(nullable = false) private Long orderItemId;
    @Column(nullable = false) private Long warehouseId;
    @Column(nullable = false) private Long warehouseStockId;
    @Column(nullable = false) private Long skuId;
    @Column(nullable = false) private Long productId;
    @Column(nullable = false) private Integer quantity;
    @Column(nullable = false, length = 24) private String status;
    private Instant paidAt;
    private Instant restoredAt;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
