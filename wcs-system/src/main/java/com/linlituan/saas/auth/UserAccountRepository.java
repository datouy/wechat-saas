package com.linlituan.saas.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByTenantIdAndUsername(Long tenantId, String username);
    Optional<UserAccount> findByIdAndTenantId(Long id, Long tenantId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserAccount u where u.id = :id and u.tenantId = :tenantId")
    Optional<UserAccount> findByIdAndTenantIdForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
    boolean existsByTenantIdAndRoleAndStatus(Long tenantId, String role, String status);
    long countByTenantIdAndRoleAndStatus(Long tenantId, String role, String status);
    long countByTenantIdAndRoleIn(Long tenantId, java.util.Collection<String> roles);
    java.util.List<UserAccount> findByTenantIdOrderByCreatedAtAsc(Long tenantId);
}

