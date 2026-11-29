package com.linlituan.saas.risk;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.RequirePermission;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@RequirePermission("settings.manage")
public class RiskControlController {
    private final RiskControlService service;

    public RiskControlController(RiskControlService service) {
        this.service = service;
    }

    @GetMapping("/api/admin/risk-events")
    public ApiResponse<List<RiskEvent>> events(@RequestParam(required = false) String decision) {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId(), decision));
    }

    @GetMapping("/api/admin/risk-rules")
    public ApiResponse<Map<String, RiskControlService.Rule>> rules() {
        return ApiResponse.ok(service.rules());
    }
}
