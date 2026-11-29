package com.linlituan.saas.promotion;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class PromotionController {
    private final PromotionService service;

    public PromotionController(PromotionService service) { this.service = service; }

    @GetMapping("/api/admin/marketing-activities")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("marketing.manage")
    public ApiResponse<List<MarketingActivity>> adminActivities() {
        return ApiResponse.ok(service.adminList(TenantContext.require().tenantId()));
    }

    @PostMapping("/api/admin/marketing-activities")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("marketing.manage")
    public ApiResponse<MarketingActivity> createActivity(@RequestBody PromotionService.ActivityRequest request) {
        return ApiResponse.ok(service.saveActivity(TenantContext.require().tenantId(), null, request));
    }

    @PutMapping("/api/admin/marketing-activities/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("marketing.manage")
    public ApiResponse<MarketingActivity> updateActivity(@PathVariable Long id,
                                                         @RequestBody PromotionService.ActivityRequest request) {
        return ApiResponse.ok(service.saveActivity(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/api/admin/full-reductions")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("marketing.manage")
    public ApiResponse<List<FullReductionRule>> reductions() {
        return ApiResponse.ok(service.reductions(TenantContext.require().tenantId()));
    }

    @PostMapping("/api/admin/full-reductions")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("marketing.manage")
    public ApiResponse<FullReductionRule> createReduction(@RequestBody PromotionService.ReductionRequest request) {
        return ApiResponse.ok(service.saveReduction(TenantContext.require().tenantId(), null, request));
    }

    @PutMapping("/api/admin/full-reductions/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("marketing.manage")
    public ApiResponse<FullReductionRule> updateReduction(@PathVariable Long id,
                                                          @RequestBody PromotionService.ReductionRequest request) {
        return ApiResponse.ok(service.saveReduction(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/api/member/marketing-activities")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<MarketingActivity>> active() {
        return ApiResponse.ok(service.active(TenantContext.require().tenantId()));
    }

    @GetMapping("/api/member/full-reductions")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<FullReductionRule>> activeReductions() {
        return ApiResponse.ok(service.activeReductions(TenantContext.require().tenantId()));
    }

    @PostMapping("/api/member/marketing-activities/{id}/bargain/start")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<BargainParticipation> startBargain(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.startBargain(context.tenantId(), context.userId(), id));
    }

    @PostMapping("/api/member/bargains/{participationId}/help")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<BargainParticipation> help(@PathVariable Long participationId) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.help(context.tenantId(), participationId, context.userId()));
    }
}
