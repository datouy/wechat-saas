package com.linlituan.saas.analytics;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@com.linlituan.saas.common.RequirePermission("analytics.view")
public class BusinessAnalyticsController {
    private final BusinessAnalyticsService service;

    public BusinessAnalyticsController(BusinessAnalyticsService service) { this.service = service; }

    @GetMapping("/api/admin/analytics/business")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<BusinessAnalyticsService.AnalyticsReport> report(
            @RequestParam(defaultValue = "30") int days) {
        return ApiResponse.ok(service.report(TenantContext.require().tenantId(), days));
    }
}
