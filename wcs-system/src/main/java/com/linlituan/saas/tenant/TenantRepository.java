package com.linlituan.saas.tenant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import jakarta.persistence.LockModeType;

import java.util.Optional;

public interface TenantRepository extends JpaRepository<Tenant, Long> {
    Optional<Tenant> findByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tenant t where t.id = :id")
    Optional<Tenant> findByIdForUpdate(@Param("id") Long id);

    @Query("select t from Tenant t where (:status is null or t.status = :status) " +
            "and (:keyword is null or lower(t.code) like lower(concat('%', :keyword, '%')) " +
            "or lower(t.name) like lower(concat('%', :keyword, '%'))) order by t.createdAt desc")
    Page<Tenant> search(@Param("keyword") String keyword, @Param("status") String status, Pageable pageable);

    long countByStatus(String status);
}

