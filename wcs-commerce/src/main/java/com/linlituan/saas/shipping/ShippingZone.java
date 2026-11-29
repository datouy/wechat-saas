package com.linlituan.saas.shipping;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "saas_shipping_zones")
@Getter
@Setter
@NoArgsConstructor
public class ShippingZone {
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
