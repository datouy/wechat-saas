package com.linlituan.saas.content;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface StorePageRepository extends JpaRepository<StorePage, Long> {
    List<StorePage> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<StorePage> findByTenantIdAndStatusOrderByPublishedAtDesc(Long tenantId, String status);
    Optional<StorePage> findByTenantIdAndSlugAndStatus(Long tenantId, String slug, String status);
}
