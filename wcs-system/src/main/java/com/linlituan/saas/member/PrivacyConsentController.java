package com.linlituan.saas.member;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.RequirePermission;
import com.linlituan.saas.security.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class PrivacyConsentController {
    private final PrivacyConsentService service;

    public PrivacyConsentController(PrivacyConsentService service) {
        this.service = service;
    }

    @GetMapping("/api/member/privacy/policy")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<PrivacyConsentService.PolicyView> policy() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.policy(context.tenantId(), context.userId()));
    }

    @PostMapping("/api/member/privacy/consent")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<PrivacyConsentService.ConsentView> consent(
            @RequestBody PrivacyConsentService.ConsentRequest request, HttpServletRequest servletRequest) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.consent(context.tenantId(), context.userId(), request,
                clientIp(servletRequest), servletRequest.getHeader("User-Agent")));
    }

    @GetMapping("/api/admin/privacy-consents")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission({"settings.manage", "member.manage"})
    public ApiResponse<List<PrivacyConsentService.ConsentView>> list() {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId()));
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr();
    }
}
