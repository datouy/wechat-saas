package com.linlituan.saas.tenant;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/platform/tenants")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class PlatformTenantController {
    private final TenantRepository tenants;
    private final TenantProvisioningService service;

    public PlatformTenantController(TenantRepository tenants, TenantProvisioningService service) {
        this.tenants = tenants;
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<TenantProvisioningService.TenantAdminView>> list() {
        return ApiResponse.ok(tenants.findAll().stream().map(TenantProvisioningService.TenantAdminView::from).toList());
    }

    @PostMapping
    public ApiResponse<TenantProvisioningService.TenantAdminView> create(
            @Valid @RequestBody TenantProvisioningService.CreateTenantRequest request) {
        if (request.code() == null || request.name() == null || request.ownerUsername() == null
                || request.ownerPassword() == null || request.ownerPassword().length() < 8
                || request.ownerDisplayName() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "租户与负责人信息不完整");
        }
        return ApiResponse.ok(TenantProvisioningService.TenantAdminView.from(service.provision(request)));
    }

    @PatchMapping("/{id}/lifecycle")
    public ApiResponse<TenantProvisioningService.TenantAdminView> lifecycle(
            @PathVariable Long id, @RequestBody TenantProvisioningService.LifecycleRequest request) {
        return ApiResponse.ok(TenantProvisioningService.TenantAdminView.from(
                service.updateLifecycle(id, request.status(), request.expiresAt())));
    }

    @PatchMapping("/{id}/plan")
    public ApiResponse<TenantProvisioningService.TenantAdminView> plan(
            @PathVariable Long id, @RequestBody TenantProvisioningService.PlanRequest request) {
        return ApiResponse.ok(TenantProvisioningService.TenantAdminView.from(service.updatePlan(id, request)));
    }
}
