package com.linlituan.saas.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/** Authenticates a Prometheus scraper only when its dedicated token matches. */
@Component
public class MetricsTokenAuthenticator {
    public static final String HEADER = "X-Metrics-Token";
    private static final String PATH = "/actuator/prometheus";

    private final byte[] expectedToken;

    public MetricsTokenAuthenticator(Environment environment) {
        this.expectedToken = environment.getProperty("app.observability.metrics-token", "")
                .trim().getBytes(StandardCharsets.UTF_8);
    }

    public void authenticate(HttpServletRequest request) {
        if (!PATH.equals(request.getRequestURI()) || expectedToken.length == 0) return;
        String supplied = request.getHeader(HEADER);
        if (supplied != null && MessageDigest.isEqual(expectedToken,
                supplied.getBytes(StandardCharsets.UTF_8))) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "prometheus", null, List.of(new SimpleGrantedAuthority("ROLE_METRICS"))));
        }
    }
}
