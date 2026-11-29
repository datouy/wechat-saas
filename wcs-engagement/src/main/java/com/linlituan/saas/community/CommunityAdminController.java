package com.linlituan.saas.community;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/community")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@com.linlituan.saas.common.RequirePermission("community.manage")
public class CommunityAdminController {
    private final CommunityService service;

    public CommunityAdminController(CommunityService service) {
        this.service = service;
    }

    @GetMapping("/communities")
    public ApiResponse<List<CommunityDtos.CommunityView>> communities() {
        return ApiResponse.ok(service.communities(TenantContext.require().tenantId()));
    }

    @PostMapping("/communities")
    public ApiResponse<CommunityDtos.CommunityView> createCommunity(
            @RequestBody CommunityDtos.CommunityRequest request) {
        return ApiResponse.ok(service.createCommunity(TenantContext.require().tenantId(), request));
    }

    @PutMapping("/communities/{id}")
    public ApiResponse<CommunityDtos.CommunityView> updateCommunity(
            @PathVariable Long id, @RequestBody CommunityDtos.CommunityRequest request) {
        return ApiResponse.ok(service.updateCommunity(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/pickup-points")
    public ApiResponse<List<CommunityDtos.PickupPointView>> pickupPoints() {
        return ApiResponse.ok(service.pickupPoints(TenantContext.require().tenantId(), false));
    }

    @PostMapping("/pickup-points")
    public ApiResponse<CommunityDtos.PickupPointView> createPickupPoint(
            @RequestBody CommunityDtos.PickupPointRequest request) {
        return ApiResponse.ok(service.createPickupPoint(TenantContext.require().tenantId(), request));
    }

    @PutMapping("/pickup-points/{id}")
    public ApiResponse<CommunityDtos.PickupPointView> updatePickupPoint(
            @PathVariable Long id, @RequestBody CommunityDtos.PickupPointRequest request) {
        return ApiResponse.ok(service.updatePickupPoint(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/leaders")
    public ApiResponse<List<CommunityDtos.LeaderView>> leaders() {
        return ApiResponse.ok(service.leaders(TenantContext.require().tenantId()));
    }

    @PostMapping("/leaders")
    public ApiResponse<CommunityDtos.LeaderView> createLeader(@RequestBody CommunityDtos.LeaderRequest request) {
        return ApiResponse.ok(service.createLeader(TenantContext.require().tenantId(), request));
    }

    @PutMapping("/leaders/{id}")
    public ApiResponse<CommunityDtos.LeaderView> updateLeader(
            @PathVariable Long id, @RequestBody CommunityDtos.LeaderRequest request) {
        return ApiResponse.ok(service.updateLeader(TenantContext.require().tenantId(), id, request));
    }
}
