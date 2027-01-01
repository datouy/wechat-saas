package com.linlituan.saas.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface OrderInventoryReservationRepository extends JpaRepository<OrderInventoryReservation, Long> {
    List<OrderInventoryReservation> findByTenantIdAndOrderIdOrderByIdAsc(Long tenantId, Long orderId);
    boolean existsByTenantIdAndOrderId(Long tenantId, Long orderId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from OrderInventoryReservation r where r.tenantId = :tenantId and r.orderId = :orderId order by r.id")
    List<OrderInventoryReservation> findForUpdate(@Param("tenantId") Long tenantId, @Param("orderId") Long orderId);
}
