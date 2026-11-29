package com.linlituan.saas.community;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
@com.linlituan.saas.common.RequirePermission({"community.manage", "community.fulfill"})
public class CommunityOperationsController {
    private final DeliveryBatchService batches;
    private final CommissionService commissions;

    public CommunityOperationsController(DeliveryBatchService batches, CommissionService commissions) {
        this.batches = batches;
        this.commissions = commissions;
    }

    @GetMapping("/delivery-batches")
    public ApiResponse<List<CommunityDtos.BatchView>> deliveryBatches() {
        return ApiResponse.ok(batches.list(TenantContext.require().tenantId()));
    }

    @PostMapping("/delivery-batches")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<CommunityDtos.BatchView> createBatch(@RequestBody CommunityDtos.BatchRequest request) {
        return ApiResponse.ok(batches.create(TenantContext.require().tenantId(), request));
    }

    @PutMapping("/delivery-batches/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<CommunityDtos.BatchView> updateBatch(
            @PathVariable Long id, @RequestBody CommunityDtos.BatchRequest request) {
        return ApiResponse.ok(batches.update(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/commissions")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<CommunityDtos.CommissionView>> commissions() {
        return ApiResponse.ok(commissions.list(TenantContext.require().tenantId()));
    }

    @PostMapping("/commissions/{id}/settle")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<CommunityDtos.CommissionView> settle(@PathVariable Long id) {
        return ApiResponse.ok(commissions.settle(TenantContext.require().tenantId(), id));
    }
}
