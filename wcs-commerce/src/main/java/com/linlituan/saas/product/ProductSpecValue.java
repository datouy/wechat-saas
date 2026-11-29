package com.linlituan.saas.product;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "saas_product_spec_values")
@Getter
@Setter
@NoArgsConstructor
public class ProductSpecValue {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long tenantId;
    @Column(nullable = false)
    private Long productId;
    @Column(nullable = false)
    private Long specId;
    @Column(name = "spec_value", nullable = false, length = 80)
    private String value;
    @Column(nullable = false)
    private Integer sortOrder = 0;
}
