package com.linlituan.saas.content;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface StoreBannerRepository extends JpaRepository<StoreBanner, Long> {
    List<StoreBanner> findByTenantIdOrderBySortOrderAscIdAsc(Long tenantId);
    List<StoreBanner> findByTenantIdAndEnabledTrueOrderBySortOrderAscIdAsc(Long tenantId);
}
