package com.linlituan.saas.shipping;

import com.linlituan.saas.tenant.TenantScoped;
import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "saas_shipping_zones")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class ShippingZone implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long templateId;
    @Column(length = 80)
    private String provincePattern;
    @Column(length = 80)
    private String cityPattern;
    @Column(nullable = false)
    private Long feeCent = 0L;
    private Long freeThresholdCent;
}
