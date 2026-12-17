package com.linlituan.saas.tenant;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.PageResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;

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
    public ApiResponse<PageResponse<TenantProvisioningService.TenantAdminView>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        String normalizedStatus = status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)
                ? null : status.trim().toUpperCase(Locale.ROOT);
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Page<Tenant> result = tenants.search(normalizedKeyword, normalizedStatus,
                PageRequest.of(Math.max(0, page - 1), Math.min(100, Math.max(1, size))));
        return ApiResponse.ok(PageResponse.of(result.getContent().stream()
                        .map(TenantProvisioningService.TenantAdminView::from).toList(),
                result.getTotalElements(), result.getTotalPages(), result.getNumber(), result.getSize()));
    }

    @GetMapping("/stats")
    public ApiResponse<TenantStats> stats() {
        return ApiResponse.ok(new TenantStats(tenants.count(), tenants.countByStatus("ACTIVE"),
                tenants.countByStatus("SUSPENDED"), tenants.countByStatus("CLOSED")));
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

    public record TenantStats(long total, long active, long suspended, long closed) { }
}
