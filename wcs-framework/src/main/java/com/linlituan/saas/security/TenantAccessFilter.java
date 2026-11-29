package com.linlituan.saas.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class TenantAccessFilter extends OncePerRequestFilter {
    private final TenantAvailabilityChecker checker;
    private final ObjectMapper objectMapper;

    public TenantAccessFilter(TenantAvailabilityChecker checker, ObjectMapper objectMapper) {
        this.checker = checker;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        TenantContext.Context context = TenantContext.optional().orElse(null);
        if (context != null) {
            try {
                checker.requireUsable(context.tenantId());
            } catch (Exception ex) {
                response.setStatus(HttpStatus.FORBIDDEN.value());
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write(objectMapper.writeValueAsString(
                        ApiResponse.error("TENANT_UNAVAILABLE", "租户已停用或已到期")));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
