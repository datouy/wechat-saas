package com.linlituan.saas.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final ObjectProvider<AccessTokenStateChecker> stateChecker;
    private final MetricsTokenAuthenticator metricsToken;

    public JwtAuthenticationFilter(JwtService jwtService, ObjectProvider<AccessTokenStateChecker> stateChecker,
                                   MetricsTokenAuthenticator metricsToken) {
        this.jwtService = jwtService;
        this.stateChecker = stateChecker;
        this.metricsToken = metricsToken;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        metricsToken.authenticate(request);
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Claims claims = jwtService.parse(header.substring(7));
                Object tenantClaim = claims.get("tenantId");
                String role = claims.get("role", String.class);
                Long userId = Long.valueOf(claims.getSubject());
                Long tenantId = ((Number) tenantClaim).longValue();
                long version = claims.get("ver", Number.class) == null ? 0L : claims.get("ver", Number.class).longValue();
                Long sessionId = claims.get("sid", Number.class) == null ? null : claims.get("sid", Number.class).longValue();
                if (!"MEMBER".equals(role)) {
                    AccessTokenStateChecker checker = stateChecker.getIfAvailable();
                    if (checker == null || !checker.isCurrent(userId, tenantId, version, sessionId)) {
                        throw new IllegalStateException("access token version is no longer valid");
                    }
                }
                TenantContext.set(new TenantContext.Context(
                        userId,
                        tenantId,
                        claims.get("username", String.class),
                        role
                ));
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        claims.getSubject(),
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()))
                );
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }
}

