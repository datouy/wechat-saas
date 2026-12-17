package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Predicate;

@Service
public class RefreshTokenService {
    private final RefreshSessionRepository sessions;
    private final SecureRandom random = new SecureRandom();
    private final long expirationDays;

    public RefreshTokenService(RefreshSessionRepository sessions,
                               @Value("${app.jwt.refresh-days:30}") long expirationDays) {
        this.sessions = sessions;
        this.expirationDays = Math.max(1, expirationDays);
    }

    @Transactional
    public Issued issue(String principalType, Long principalId, Long tenantId, long tokenVersion) {
        return issue(principalType, principalId, tenantId, tokenVersion, UUID.randomUUID().toString());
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
            sessions.revokeAll(principal.type(), principal.id(), now);
            throw AuthErrors.invalidRefresh();
        }
        Issued issued = issue(principal.type(), principal.id(), principal.tenantId(),
                principal.tokenVersion(), current.getFamilyId());
        current.setRevokedAt(now);
        current.setLastUsedAt(now);
        current.setReplacedByHash(hash(issued.refreshToken()));
        // Flush before returning so a concurrent replay of the old token can observe the
        // revocation immediately instead of racing an entity-manager flush at transaction end.
        sessions.saveAndFlush(current);
        return new Rotated(principal, issued.refreshToken(), issued.expiresAt());
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        sessions.findByTokenHash(hash(rawToken)).ifPresent(session -> {
            if (session.getRevokedAt() == null) session.setRevokedAt(Instant.now());
            sessions.save(session);
        });
    }

    public void revokeAll(String principalType, Long principalId) {
        sessions.revokeAll(principalType, principalId, Instant.now());
    }

    private Issued issue(String type, Long id, Long tenantId, long tokenVersion, String familyId) {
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
        session.setExpiresAt(Instant.now().plusSeconds(expirationDays * 86400));
        sessions.save(session);
        return new Issued(raw, session.getExpiresAt());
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

    public record Issued(String refreshToken, Instant expiresAt) { }
    public record Rotated(Principal principal, String refreshToken, Instant expiresAt) { }
    public record Principal(String type, Long id, Long tenantId, long tokenVersion) { }
}
