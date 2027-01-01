package com.linlituan.saas.wechat;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/wechat-config")
@PreAuthorize("hasRole('OWNER')")
@com.linlituan.saas.common.RequirePermission("wechat.manage")
public class WechatTenantConfigController {
    private final TenantWechatConfigService configs;

    public WechatTenantConfigController(TenantWechatConfigService configs) {
        this.configs = configs;
    }

    @GetMapping
    public ApiResponse<TenantWechatConfigService.AdminView> view() {
        return ApiResponse.ok(configs.view(TenantContext.require().tenantId()));
    }

    @PutMapping
    public ApiResponse<TenantWechatConfigService.AdminView> update(
            @RequestBody TenantWechatConfigService.UpdateRequest request) {
        return ApiResponse.ok(configs.updateForAdmin(TenantContext.require().tenantId(), request));
    }

    @PostMapping("/probe")
    public ApiResponse<TenantWechatConfigService.WechatConnectivityProbe> probe() {
        return ApiResponse.ok(configs.probe(TenantContext.require().tenantId()));
    }
}
