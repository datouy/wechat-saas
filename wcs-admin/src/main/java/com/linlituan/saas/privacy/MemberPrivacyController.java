package com.linlituan.saas.privacy;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class MemberPrivacyController {
    private final MemberPrivacyService service;

    public MemberPrivacyController(MemberPrivacyService service) {
        this.service = service;
    }

    @GetMapping("/api/member/privacy/export")
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> export() {
        TenantContext.Context context = TenantContext.require();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(service.export(context.tenantId(), context.userId())));
    }

    @PostMapping("/api/member/privacy/account/close")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<Map<String, Object>> close(@RequestBody CloseRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.closeAccount(context.tenantId(), context.userId(),
                request == null ? null : request.confirmation()));
    }

    public record CloseRequest(String confirmation) { }
}
