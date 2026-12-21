package com.linlituan.saas.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {
    private final SecretKey key;
    private final long accessExpirationMinutes;

    public JwtService(Environment environment) {
        String secret = environment.getProperty("app.jwt.secret", "");
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT secret must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessExpirationMinutes = environment.getProperty("app.jwt.access-minutes", Long.class, 15L);
    }

    public String issue(Long userId, Long tenantId, String username, String role, long tokenVersion) {
        return issue(userId, tenantId, username, role, tokenVersion, null);
    }

    public String issue(Long userId, Long tenantId, String username, String role, long tokenVersion,
                        Long sessionId) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(userId))
                .claim("tenantId", tenantId)
                .claim("username", username)
                .claim("role", role)
                .claim("ver", tokenVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessExpirationMinutes, ChronoUnit.MINUTES)));
        if (sessionId != null) builder.claim("sid", sessionId);
        return builder.signWith(key).compact();
    }

    public String issue(Long userId, Long tenantId, String username, String role) {
        return issue(userId, tenantId, username, role, 0L);
    }

    public String issueMember(Long memberId, Long tenantId, String openid, String nickname) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(memberId))
                .claim("tenantId", tenantId)
                .claim("username", openid)
                .claim("role", "MEMBER")
                .claim("nickname", nickname)
                .claim("ver", 0L)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessExpirationMinutes, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    public long accessExpirationSeconds() {
        return accessExpirationMinutes * 60L;
    }
}

