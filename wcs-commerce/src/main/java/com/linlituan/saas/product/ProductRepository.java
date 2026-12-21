package com.linlituan.saas.product;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
    Page<Product> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    Page<Product> findByTenantIdAndNameContainingIgnoreCaseOrderByCreatedAtDesc(Long tenantId, String keyword, Pageable pageable);
    Page<Product> findByTenantIdAndOnSaleTrueOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    Page<Product> findByTenantIdAndOnSaleTrueAndNameContainingIgnoreCaseOrderByCreatedAtDesc(
            Long tenantId, String keyword, Pageable pageable);
    long countByTenantIdAndCategoryId(Long tenantId, Long categoryId);
    long countByTenantId(Long tenantId);
    long countByTenantIdAndOnSaleTrue(Long tenantId);
    long countByTenantIdAndOnSaleTrueAndStockLessThanEqual(Long tenantId, Integer stock);
    Optional<Product> findByIdAndTenantId(Long id, Long tenantId);
    Optional<Product> findByIdAndTenantIdAndOnSaleTrue(Long id, Long tenantId);
    java.util.List<Product> findByIdInAndTenantId(java.util.Collection<Long> ids, Long tenantId);
    java.util.List<Product> findTop20ByTenantIdAndOnSaleTrueOrderBySalesDesc(Long tenantId);
    java.util.List<Product> findTop20ByTenantIdAndOnSaleTrueAndCategoryIdInOrderBySalesDesc(
            Long tenantId, java.util.Collection<Long> categoryIds);
    java.util.List<Product> findTop20ByTenantIdAndOnSaleTrueAndCategoryIdInAndIdNotInOrderBySalesDesc(
            Long tenantId, java.util.Collection<Long> categoryIds, java.util.Collection<Long> excludedIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id and p.tenantId = :tenantId")
    Optional<Product> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
}

