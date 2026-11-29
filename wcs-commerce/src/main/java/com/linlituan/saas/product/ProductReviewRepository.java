package com.linlituan.saas.product;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Long> {
    List<ProductReview> findByTenantIdAndProductIdAndStatusOrderByCreatedAtDesc(Long tenantId, Long productId, String status);
    List<ProductReview> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<ProductReview> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByOrderItemId(Long orderItemId);
}
