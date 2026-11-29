package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.linlituan.saas.security.PermissionService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('OWNER')")
@com.linlituan.saas.common.RequirePermission("staff.manage")
public class UserAdminController {
    private final UserAdminService service;
    private final PermissionService permissions;

    public UserAdminController(UserAdminService service, PermissionService permissions) {
        this.service = service;
        this.permissions = permissions;
    }

    @GetMapping
    public ApiResponse<List<UserAdminDtos.View>> list() {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId()));
    }

    @PostMapping
    public ApiResponse<UserAdminDtos.View> create(@Valid @RequestBody UserAdminDtos.CreateRequest request) {
        return ApiResponse.ok(service.create(TenantContext.require().tenantId(), request));
    }

    @PutMapping("/{id}")
    public ApiResponse<UserAdminDtos.View> update(@PathVariable Long id,
                                                  @RequestBody UserAdminDtos.UpdateRequest request) {
        return ApiResponse.ok(service.update(TenantContext.require().tenantId(), id, request));
    }

    @PutMapping("/{id}/password")
    public ApiResponse<Void> resetPassword(@PathVariable Long id,
                                           @Valid @RequestBody UserAdminDtos.PasswordResetRequest request) {
        service.resetPassword(TenantContext.require().tenantId(), id, request);
        return ApiResponse.ok(null);
    }

    @GetMapping("/permissions")
    public ApiResponse<Map<String, String>> permissionCatalog() {
        return ApiResponse.ok(permissions.catalog());
    }
}
