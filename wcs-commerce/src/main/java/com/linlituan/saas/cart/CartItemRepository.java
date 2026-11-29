package com.linlituan.saas.cart;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {
    List<CartItem> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
    Optional<CartItem> findByTenantIdAndMemberIdAndProductId(Long tenantId, Long memberId, Long productId);
    Optional<CartItem> findByIdAndTenantIdAndMemberId(Long id, Long tenantId, Long memberId);
    void deleteByTenantIdAndMemberId(Long tenantId, Long memberId);
}
