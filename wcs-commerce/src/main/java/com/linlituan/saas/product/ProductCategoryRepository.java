package com.linlituan.saas.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface ProductCategoryRepository extends JpaRepository<ProductCategory, Long> {
    Optional<ProductCategory> findByIdAndTenantId(Long id, Long tenantId);
    List<ProductCategory> findByTenantIdOrderBySortOrderAscIdAsc(Long tenantId);
    List<ProductCategory> findByTenantIdAndEnabledTrueOrderBySortOrderAscIdAsc(Long tenantId);
    boolean existsByTenantIdAndParentId(Long tenantId, Long parentId);
    boolean existsByTenantIdAndParentIdAndNameIgnoreCase(Long tenantId, Long parentId, String name);
    boolean existsByTenantIdAndParentIdAndNameIgnoreCaseAndIdNot(Long tenantId, Long parentId, String name, Long id);
    long countByTenantIdAndEnabledTrue(Long tenantId);
}

