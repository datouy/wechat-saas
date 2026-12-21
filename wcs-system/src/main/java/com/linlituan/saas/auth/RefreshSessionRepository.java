package com.linlituan.saas.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshSession> findByTokenHash(String tokenHash);

    Optional<RefreshSession> findByTokenHashAndTenantIdAndPrincipalTypeAndPrincipalId(
            String tokenHash, Long tenantId, String principalType, Long principalId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshSession> findByIdAndTenantIdAndPrincipalTypeAndPrincipalId(
            Long id, Long tenantId, String principalType, Long principalId);

    Optional<RefreshSession> findByIdAndTenantIdAndPrincipalTypeAndPrincipalIdAndRevokedAtIsNullAndExpiresAtAfter(
            Long id, Long tenantId, String principalType, Long principalId, Instant now);

    List<RefreshSession> findByTenantIdAndPrincipalTypeAndPrincipalIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
            Long tenantId, String principalType, Long principalId, Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<RefreshSession> findByTenantIdAndPrincipalTypeAndPrincipalIdAndRevokedAtIsNullOrderByIdAsc(
            Long tenantId, String principalType, Long principalId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<RefreshSession> findByTenantIdAndFamilyIdAndRevokedAtIsNullOrderByIdAsc(Long tenantId, String familyId);

    @Modifying
    @Query("update RefreshSession s set s.revokedAt = :now where s.principalType = :type " +
            "and s.principalId = :id and s.revokedAt is null")
    int revokeAll(@Param("type") String principalType, @Param("id") Long principalId,
                  @Param("now") Instant now);

    @Modifying
    @Query("update RefreshSession s set s.revokedAt = :now where s.familyId = :familyId and s.revokedAt is null")
    int revokeFamily(@Param("familyId") String familyId, @Param("now") Instant now);

    @Modifying
    @Query("delete from RefreshSession s where s.expiresAt < :before or s.revokedAt < :before")
    int deleteExpired(@Param("before") Instant before);
}
