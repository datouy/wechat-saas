package com.linlituan.saas.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductSpecRepository extends JpaRepository<ProductSpec, Long> {
    List<ProductSpec> findByTenantIdAndProductIdOrderBySortOrderAscIdAsc(Long tenantId, Long productId);
    void deleteByTenantIdAndProductId(Long tenantId, Long productId);
}
