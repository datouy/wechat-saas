package com.linlituan.saas.community;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface LeaderWithdrawalRepository extends JpaRepository<LeaderWithdrawal, Long> {
    List<LeaderWithdrawal> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Page<LeaderWithdrawal> findByTenantIdOrderByCreatedAtDesc(Long tenantId, Pageable pageable);
    List<LeaderWithdrawal> findByTenantIdAndMemberIdOrderByCreatedAtDesc(Long tenantId, Long memberId);
    long countByTenantIdAndStatus(Long tenantId, String status);
    Optional<LeaderWithdrawal> findByIdAndTenantId(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from LeaderWithdrawal w where w.id = :id and w.tenantId = :tenantId")
    Optional<LeaderWithdrawal> findForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);
}
