package com.linlituan.saas.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductSpecValueRepository extends JpaRepository<ProductSpecValue, Long> {
    List<ProductSpecValue> findByTenantIdAndProductIdOrderBySortOrderAscIdAsc(Long tenantId, Long productId);
    void deleteByTenantIdAndProductId(Long tenantId, Long productId);
}
