package com.linlituan.saas.content;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ContentPostRepository extends JpaRepository<ContentPost, Long> {
    List<ContentPost> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<ContentPost> findByTenantIdAndStatusOrderByPublishedAtDesc(Long tenantId, String status);
    Optional<ContentPost> findByIdAndTenantIdAndStatus(Long id, Long tenantId, String status);
}
