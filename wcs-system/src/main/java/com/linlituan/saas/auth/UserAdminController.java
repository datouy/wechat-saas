package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('OWNER')")
public class UserAdminController {
    private final UserAdminService service;

    public UserAdminController(UserAdminService service) {
        this.service = service;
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
}
