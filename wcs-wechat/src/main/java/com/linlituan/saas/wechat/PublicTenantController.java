package com.linlituan.saas.wechat;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantResolver;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/tenant")
public class PublicTenantController {
    private final TenantResolver resolver;
    private final String defaultTenant;

    public PublicTenantController(TenantResolver resolver, Environment environment) {
        this.resolver = resolver;
        this.defaultTenant = environment.getProperty("app.tenant.default-code", "t-default");
    }

    @GetMapping("/resolve")
    public ApiResponse<WechatDtos.TenantResolution> resolve(
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenant,
            @RequestHeader(value = "X-Forwarded-Host", required = false) String forwardedHost,
            @RequestHeader(value = "Host", required = false) String host,
            @RequestParam(value = "tenant", required = false) String requestedTenant,
            @RequestParam(value = "scene", required = false) String scene,
            @RequestParam(value = "appId", required = false) String appId) {
        Tenant resolved = resolver.resolve(firstNonBlank(tenant, requestedTenant), scene,
                firstNonBlank(forwardedHost, host), appId, defaultTenant);
        return ApiResponse.ok(new WechatDtos.TenantResolution(
                resolved.getId(), resolved.getCode(), resolved.getName(), "AUTO"));
    }

    private String firstNonBlank(String first, String second) {
        return first == null || first.isBlank() ? second : first;
    }
}
