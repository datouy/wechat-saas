package com.linlituan.saas.form;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface FormRepository extends JpaRepository<FormEntity, Long> {
    List<FormEntity> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<FormEntity> findByIdAndTenantId(Long id, Long tenantId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FormEntity f where f.id = :id and f.tenantId = :tenantId")
    Optional<FormEntity> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
}

