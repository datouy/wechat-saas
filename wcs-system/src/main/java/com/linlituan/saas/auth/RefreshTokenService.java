package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.AccessStateCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Predicate;

@Service
public class RefreshTokenService {
    private final RefreshSessionRepository sessions;
    private final AccessStateCache accessCache;
    private final SecureRandom random = new SecureRandom();
    private final long expirationDays;

    public RefreshTokenService(RefreshSessionRepository sessions, AccessStateCache accessCache,
                               @Value("${app.jwt.refresh-days:30}") long expirationDays) {
        this.sessions = sessions;
        this.accessCache = accessCache;
        this.expirationDays = Math.max(1, expirationDays);
    }

    @Transactional
    public Issued issue(String principalType, Long principalId, Long tenantId, long tokenVersion) {
        return issue(principalType, principalId, tenantId, tokenVersion, UUID.randomUUID().toString(),
                ClientDeviceDescriptor.unknown());
    }

    @Transactional
    public Issued issue(String principalType, Long principalId, Long tenantId, long tokenVersion,
                        ClientDeviceDescriptor device) {
        return issue(principalType, principalId, tenantId, tokenVersion, UUID.randomUUID().toString(),
                device == null ? ClientDeviceDescriptor.unknown() : device);
    }

    // Replay detection is a security event that must survive the subsequent authentication
    // failure. Without noRollbackFor, throwing REFRESH_INVALID would undo the family revocation.
    @Transactional(noRollbackFor = ApiException.class)
    public Rotated rotate(String rawToken, Predicate<Principal> validator) {
        String hash = hash(rawToken);
        RefreshSession current = sessions.findByTokenHash(hash)
                .orElseThrow(AuthErrors::invalidRefresh);
        Instant now = Instant.now();
        if (current.getRevokedAt() != null) {
            // Presenting a previously rotated token indicates replay. Revoke the complete family.
            revokeFamilySessions(current);
            sessions.revokeFamily(current.getFamilyId(), now);
            throw AuthErrors.invalidRefresh();
        }
        if (!current.getExpiresAt().isAfter(now)) {
            current.setRevokedAt(now);
            sessions.save(current);
            throw AuthErrors.invalidRefresh();
        }
        Principal principal = new Principal(current.getPrincipalType(), current.getPrincipalId(),
                current.getTenantId(), current.getTokenVersion());
        if (!validator.test(principal)) {
            revokePrincipalSessions(principal);
            sessions.revokeAll(principal.type(), principal.id(), now);
            throw AuthErrors.invalidRefresh();
        }
        Issued issued = issue(principal.type(), principal.id(), principal.tenantId(),
                principal.tokenVersion(), current.getFamilyId(), device(current));
        current.setRevokedAt(now);
        current.setLastUsedAt(now);
        current.setReplacedByHash(hash(issued.refreshToken()));
        // Flush before returning so a concurrent replay of the old token can observe the
        // revocation immediately instead of racing an entity-manager flush at transaction end.
        sessions.saveAndFlush(current);
        accessCache.evictSession(current.getTenantId(), current.getId());
        return new Rotated(principal, issued.refreshToken(), issued.expiresAt(), issued.sessionId());
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        sessions.findByTokenHash(hash(rawToken)).ifPresent(session -> {
            if (session.getRevokedAt() == null) session.setRevokedAt(Instant.now());
            sessions.save(session);
            accessCache.evictSession(session.getTenantId(), session.getId());
        });
    }

    @Transactional
    public void revokeAll(String principalType, Long principalId, Long tenantId) {
        Instant now = Instant.now();
        for (RefreshSession session : sessions.findByTenantIdAndPrincipalTypeAndPrincipalIdAndRevokedAtIsNullOrderByIdAsc(
                tenantId, principalType, principalId)) {
            accessCache.evictSession(session.getTenantId(), session.getId());
        }
        sessions.revokeAll(principalType, principalId, now);
    }

    public List<RefreshSession> activeSessions(String type, Long principalId, Long tenantId) {
        return sessions.findByTenantIdAndPrincipalTypeAndPrincipalIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
                tenantId, type, principalId, Instant.now());
    }

    public Long currentSessionId(String type, Long principalId, Long tenantId, String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return null;
        return sessions.findByTokenHashAndTenantIdAndPrincipalTypeAndPrincipalId(
                        hash(rawToken), tenantId, type, principalId)
                .filter(session -> session.getRevokedAt() == null)
                .filter(session -> session.getExpiresAt().isAfter(Instant.now()))
                .map(RefreshSession::getId)
                .orElse(null);
    }

    @Transactional
    public boolean revokeSession(String type, Long principalId, Long tenantId, Long sessionId) {
        RefreshSession session = sessions.findByIdAndTenantIdAndPrincipalTypeAndPrincipalId(
                        sessionId, tenantId, type, principalId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "登录设备不存在"));
        if (session.getRevokedAt() != null) return false;
        session.setRevokedAt(Instant.now());
        sessions.save(session);
        accessCache.evictSession(tenantId, sessionId);
        return true;
    }

    @Transactional
    public int revokeOthers(String type, Long principalId, Long tenantId, Long currentSessionId) {
        if (currentSessionId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CURRENT_SESSION_REQUIRED", "缺少当前登录设备信息，请重新登录后再试");
        }
        Instant now = Instant.now();
        int revoked = 0;
        for (RefreshSession session : sessions.findByTenantIdAndPrincipalTypeAndPrincipalIdAndRevokedAtIsNullOrderByIdAsc(
                tenantId, type, principalId)) {
            if (session.getId().equals(currentSessionId) || !session.getExpiresAt().isAfter(now)) continue;
            session.setRevokedAt(now);
            sessions.save(session);
            accessCache.evictSession(tenantId, session.getId());
            revoked++;
        }
        return revoked;
    }

    @Transactional
    public int deleteExpired(java.time.Duration retention) {
        java.time.Duration safeRetention = retention == null || retention.isNegative()
                ? java.time.Duration.ofDays(7) : retention;
        return sessions.deleteExpired(Instant.now().minus(safeRetention));
    }

    private Issued issue(String type, Long id, Long tenantId, long tokenVersion, String familyId,
                         ClientDeviceDescriptor device) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshSession session = new RefreshSession();
        session.setPrincipalType(type);
        session.setPrincipalId(id);
        session.setTenantId(tenantId);
        session.setFamilyId(familyId);
        session.setTokenHash(hash(raw));
        session.setTokenVersion(tokenVersion);
        session.setClientLabel(device.label());
        session.setIpAddress(device.ipAddress());
        session.setUserAgent(device.userAgent());
        session.setExpiresAt(Instant.now().plusSeconds(expirationDays * 86400));
        sessions.save(session);
        return new Issued(raw, session.getExpiresAt(), session.getId());
    }

    private ClientDeviceDescriptor device(RefreshSession session) {
        return new ClientDeviceDescriptor(session.getClientLabel(), session.getIpAddress(), session.getUserAgent());
    }

    private void revokeFamilySessions(RefreshSession current) {
        for (RefreshSession session : sessions.findByTenantIdAndFamilyIdAndRevokedAtIsNullOrderByIdAsc(
                current.getTenantId(), current.getFamilyId())) {
            accessCache.evictSession(session.getTenantId(), session.getId());
        }
    }

    private void revokePrincipalSessions(Principal principal) {
        for (RefreshSession session : sessions.findByTenantIdAndPrincipalTypeAndPrincipalIdAndRevokedAtIsNullOrderByIdAsc(
                principal.tenantId(), principal.type(), principal.id())) {
            accessCache.evictSession(session.getTenantId(), session.getId());
        }
    }

    private String hash(String value) {
        if (value == null || value.isBlank()) throw AuthErrors.invalidRefresh();
        try {
            return java.util.HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static final class AuthErrors {
        static ApiException invalidRefresh() {
            return new ApiException(HttpStatus.UNAUTHORIZED, "REFRESH_INVALID", "登录状态已失效，请重新登录");
        }
    }

    public record Issued(String refreshToken, Instant expiresAt, Long sessionId) { }
    public record Rotated(Principal principal, String refreshToken, Instant expiresAt, Long sessionId) { }
    public record Principal(String type, Long id, Long tenantId, long tokenVersion) { }
}
