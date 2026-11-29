package com.linlituan.saas.shipping;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LogisticsTrackRepository extends JpaRepository<LogisticsTrack, Long> {
    List<LogisticsTrack> findByTenantIdAndOrderIdOrderByNodeTimeDesc(Long tenantId, Long orderId);
    boolean existsByTenantIdAndOrderIdAndNodeTimeAndDescription(
            Long tenantId, Long orderId, java.time.Instant nodeTime, String description);
}
