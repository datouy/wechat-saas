package com.linlituan.saas.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByTenantIdAndUsername(Long tenantId, String username);
    Optional<UserAccount> findByIdAndTenantId(Long id, Long tenantId);
    boolean existsByTenantIdAndRoleAndStatus(Long tenantId, String role, String status);
    long countByTenantIdAndRoleAndStatus(Long tenantId, String role, String status);
    java.util.List<UserAccount> findByTenantIdOrderByCreatedAtAsc(Long tenantId);
}

