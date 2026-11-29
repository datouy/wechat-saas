package com.linlituan.saas.wechat;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.tenant.TenantService;
import jakarta.validation.Valid;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/wx")
public class WechatLoginController {
    private final WechatAuthService authService;
    private final TenantService tenants;
    private final String defaultTenant;

    public WechatLoginController(WechatAuthService authService, Environment environment, TenantService tenants) {
        this.authService = authService;
        this.defaultTenant = environment.getProperty("app.tenant.default-code", "t-default");
        this.tenants = tenants;
    }

    @PostMapping("/login")
    public ApiResponse<WechatDtos.LoginResponse> login(@RequestHeader(value = "X-Tenant-Id", required = false) String tenant,
                                                       @Valid @RequestBody WechatDtos.LoginRequest request) {
        String tenantCode = tenant == null || tenant.isBlank() ? defaultTenant : tenant;
        tenants.requireByCode(tenantCode);
        return ApiResponse.ok(authService.login(tenantCode, request.code()));
    }
}

