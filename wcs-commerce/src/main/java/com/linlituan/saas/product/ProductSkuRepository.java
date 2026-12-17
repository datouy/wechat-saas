package com.linlituan.saas.product;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductSkuRepository extends JpaRepository<ProductSku, Long> {
    List<ProductSku> findByTenantIdAndProductIdOrderByIdAsc(Long tenantId, Long productId);
    @Query("select s from ProductSku s where s.tenantId = :tenantId and s.productId in :productIds")
    List<ProductSku> findByTenantIdAndProductIdIn(@Param("productIds") java.util.Collection<Long> productIds,
                                                  @Param("tenantId") Long tenantId);
    List<ProductSku> findByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(Long tenantId, Long productId);
    Optional<ProductSku> findByIdAndTenantIdAndProductId(Long id, Long tenantId, Long productId);
    Optional<ProductSku> findFirstByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(Long tenantId, Long productId);
    Optional<ProductSku> findByTenantIdAndSkuCode(Long tenantId, String skuCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ProductSku s where s.id = :id and s.tenantId = :tenantId and s.productId = :productId")
    Optional<ProductSku> findForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId,
                                      @Param("productId") Long productId);
}
