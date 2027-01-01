package com.linlituan.saas.product;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Long> {
    List<ProductReview> findByTenantIdAndProductIdAndStatusOrderByCreatedAtDesc(Long tenantId, Long productId, String status);
    List<ProductReview> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Page<ProductReview> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    Optional<ProductReview> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByOrderItemId(Long orderItemId);
}
