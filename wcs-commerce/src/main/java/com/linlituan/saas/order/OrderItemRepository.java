package com.linlituan.saas.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    List<OrderItem> findByOrderId(Long orderId);
    List<OrderItem> findByOrderIdIn(java.util.Collection<Long> orderIds);
    java.util.Optional<OrderItem> findByIdAndOrderId(Long id, Long orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select oi from OrderItem oi where oi.id = :id")
    java.util.Optional<OrderItem> findByIdForUpdate(@Param("id") Long id);

    @Query("select count(oi) from OrderItem oi, Order o where oi.orderId = o.id "
            + "and o.tenantId = :tenantId and o.memberId = :memberId and oi.productId = :productId "
            + "and o.id <> :excludeOrderId and o.paidAt is not null")
    long countPreviousPurchases(@Param("tenantId") Long tenantId, @Param("memberId") Long memberId,
                                @Param("productId") Long productId, @Param("excludeOrderId") Long excludeOrderId);

    @Query("select distinct oi.productId from OrderItem oi, Order o where oi.orderId = o.id "
            + "and o.tenantId = :tenantId and o.memberId = :memberId and o.paidAt is not null")
    List<Long> findPurchasedProductIds(@Param("tenantId") Long tenantId, @Param("memberId") Long memberId);
}

