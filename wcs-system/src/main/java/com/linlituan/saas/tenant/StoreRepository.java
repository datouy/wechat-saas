package com.linlituan.saas.tenant;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StoreRepository extends JpaRepository<Store, Long> {
    List<Store> findByTenantIdOrderByIsDefaultDescCreatedAtAsc(Long tenantId);
    List<Store> findByTenantIdAndEnabledTrueOrderByIsDefaultDescCreatedAtAsc(Long tenantId);
    Optional<Store> findByIdAndTenantId(Long id, Long tenantId);
    Optional<Store> findFirstByTenantIdAndEnabledTrueOrderByIsDefaultDescIdAsc(Long tenantId);
    Optional<Store> findByTenantIdAndCode(Long tenantId, String code);
    long countByTenantId(Long tenantId);
}
