package com.linlituan.saas.product;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ProductMetricDailyRepository extends JpaRepository<ProductMetricDaily, Long> {
    Optional<ProductMetricDaily> findByTenantIdAndProductIdAndMetricDate(Long tenantId, Long productId, LocalDate date);

    @Query("select m.productId as productId, "
            + "sum(m.views + m.cartAdds * 3 + m.purchases * 10 + m.repurchases * 15) as score "
            + "from ProductMetricDaily m where m.tenantId = :tenantId and m.metricDate >= :from "
            + "group by m.productId order by score desc")
    List<ProductScore> findScores(@Param("tenantId") Long tenantId, @Param("from") LocalDate from);

    interface ProductScore {
        Long getProductId();
        Long getScore();
    }
}
