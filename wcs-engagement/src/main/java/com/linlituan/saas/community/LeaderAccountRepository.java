package com.linlituan.saas.community;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface LeaderAccountRepository extends JpaRepository<LeaderAccount, Long> {
    Optional<LeaderAccount> findByTenantIdAndLeaderId(Long tenantId, Long leaderId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from LeaderAccount a where a.tenantId = :tenantId and a.leaderId = :leaderId")
    Optional<LeaderAccount> findForUpdate(@Param("tenantId") Long tenantId, @Param("leaderId") Long leaderId);
}
