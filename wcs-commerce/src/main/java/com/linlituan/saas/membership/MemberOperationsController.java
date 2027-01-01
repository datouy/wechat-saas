package com.linlituan.saas.membership;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.RequirePermission;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class MemberOperationsController {
    private final MemberOperationsService service;

    public MemberOperationsController(MemberOperationsService service) {
        this.service = service;
    }

    @GetMapping("/api/admin/member-levels")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<List<MemberLevel>> levels() {
        return ApiResponse.ok(service.levels(TenantContext.require().tenantId()));
    }

    @PostMapping("/api/admin/member-levels")
    @PreAuthorize("hasRole('OWNER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<MemberLevel> createLevel(@RequestBody MemberOperationsService.LevelRequest request) {
        return ApiResponse.ok(service.saveLevel(TenantContext.require().tenantId(), null, request));
    }

    @PutMapping("/api/admin/member-levels/{id}")
    @PreAuthorize("hasRole('OWNER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<MemberLevel> updateLevel(@PathVariable Long id,
                                                @RequestBody MemberOperationsService.LevelRequest request) {
        return ApiResponse.ok(service.saveLevel(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/api/admin/member-tags")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<List<MemberTag>> tags() {
        return ApiResponse.ok(service.tags(TenantContext.require().tenantId()));
    }

    @PostMapping("/api/admin/member-tags")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<MemberTag> createTag(@RequestBody MemberOperationsService.TagRequest request) {
        return ApiResponse.ok(service.saveTag(TenantContext.require().tenantId(), request));
    }

    @PutMapping("/api/admin/members/{id}/tags")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<Void> assignTags(@PathVariable Long id, @RequestBody Map<String, List<Long>> body) {
        service.assignTags(TenantContext.require().tenantId(), id,
                body == null ? List.of() : body.getOrDefault("tagIds", List.of()));
        return ApiResponse.ok(null);
    }

    @GetMapping("/api/admin/points-products")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<List<PointsProduct>> pointsProducts() {
        return ApiResponse.ok(service.pointsProducts(TenantContext.require().tenantId(), false));
    }

    @PostMapping("/api/admin/points-products")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<PointsProduct> createPointsProduct(
            @RequestBody MemberOperationsService.PointsProductRequest request) {
        return ApiResponse.ok(service.savePointsProduct(TenantContext.require().tenantId(), null, request));
    }

    @PutMapping("/api/admin/points-products/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<PointsProduct> updatePointsProduct(@PathVariable Long id,
                                                          @RequestBody MemberOperationsService.PointsProductRequest request) {
        return ApiResponse.ok(service.savePointsProduct(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/api/admin/marketing-campaigns")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<List<MarketingCampaign>> campaigns() {
        return ApiResponse.ok(service.campaigns(TenantContext.require().tenantId()));
    }

    @PostMapping("/api/admin/marketing-campaigns")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<MarketingCampaign> createCampaign(
            @RequestBody MemberOperationsService.CampaignRequest request) {
        return ApiResponse.ok(service.saveCampaign(TenantContext.require().tenantId(), request));
    }

    @PostMapping("/api/admin/marketing-campaigns/{id}/send")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("marketing.manage")
    public ApiResponse<MarketingCampaign> sendCampaign(@PathVariable Long id) {
        return ApiResponse.ok(service.sendCampaign(TenantContext.require().tenantId(), id));
    }

    @GetMapping("/api/member/levels")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<MemberLevel>> memberLevels() {
        return ApiResponse.ok(service.levels(TenantContext.require().tenantId()).stream()
                .filter(MemberLevel::getEnabled).toList());
    }

    @GetMapping("/api/member/membership")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<MemberOperationsService.MemberProfile> membership() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.memberProfile(context.tenantId(), context.userId()));
    }

    @GetMapping("/api/member/points-products")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<PointsProduct>> memberPointsProducts() {
        return ApiResponse.ok(service.pointsProducts(TenantContext.require().tenantId(), true));
    }

    @PostMapping("/api/member/points-products/{id}/redeem")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<PointsRedemption> redeem(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.redeem(context.tenantId(), context.userId(), id));
    }

    @GetMapping("/api/member/points-redemptions")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<PointsRedemption>> redemptions() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.myRedemptions(context.tenantId(), context.userId()));
    }

    @GetMapping("/api/member/marketing-messages")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<MarketingMessage>> messages() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.messages(context.tenantId(), context.userId()));
    }
}
