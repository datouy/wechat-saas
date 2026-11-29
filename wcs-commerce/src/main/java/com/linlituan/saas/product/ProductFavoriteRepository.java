package com.linlituan.saas.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProductFavoriteRepository extends JpaRepository<ProductFavorite, Long> {
    Optional<ProductFavorite> findByTenantIdAndMemberIdAndProductId(Long tenantId, Long memberId, Long productId);
    List<ProductFavorite> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
}
