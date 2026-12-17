package com.linlituan.saas.wechat;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantResolver;
import jakarta.validation.Valid;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/wx")
public class WechatLoginController {
    private final WechatAuthService authService;
    private final TenantResolver tenantResolver;
    private final String defaultTenant;

    public WechatLoginController(WechatAuthService authService, Environment environment, TenantResolver tenantResolver) {
        this.authService = authService;
        this.defaultTenant = environment.getProperty("app.tenant.default-code", "t-default");
        this.tenantResolver = tenantResolver;
    }

    @PostMapping("/login")
    public ApiResponse<WechatDtos.LoginResponse> login(@RequestHeader(value = "X-Tenant-Id", required = false) String tenant,
                                                       @RequestHeader(value = "X-Forwarded-Host", required = false) String forwardedHost,
                                                       @RequestHeader(value = "Host", required = false) String host,
                                                       @Valid @RequestBody WechatDtos.LoginRequest request) {
        Tenant resolved = tenantResolver.resolve(firstNonBlank(tenant, request.tenantCode()), request.scene(),
                firstNonBlank(forwardedHost, host), request.appId(), defaultTenant);
        return ApiResponse.ok(authService.login(resolved.getCode(), request.code()));
    }

    @PostMapping("/refresh")
    public ApiResponse<WechatDtos.RefreshResponse> refresh(@Valid @RequestBody WechatDtos.RefreshRequest request) {
        return ApiResponse.ok(authService.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody(required = false) WechatDtos.LogoutRequest request) {
        authService.logout(request == null ? null : request.refreshToken());
        return ApiResponse.ok(null);
    }

    private String firstNonBlank(String first, String second) {
        return first == null || first.isBlank() ? second : first;
    }
}

