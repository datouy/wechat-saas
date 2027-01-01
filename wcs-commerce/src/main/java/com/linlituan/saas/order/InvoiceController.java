package com.linlituan.saas.order;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.RequirePermission;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class InvoiceController {
    private final InvoiceService service;
    private final com.linlituan.saas.security.PermissionService permissions;

    public InvoiceController(InvoiceService service,
                             com.linlituan.saas.security.PermissionService permissions) {
        this.service = service;
        this.permissions = permissions;
    }

    @GetMapping("/api/member/invoices")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<InvoiceDtos.View>> mine() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.mine(context.tenantId(), context.userId()));
    }

    @PostMapping("/api/member/invoices")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<InvoiceDtos.View> request(@Valid @RequestBody InvoiceDtos.Request request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.request(context.tenantId(), context.userId(), request));
    }

    @GetMapping("/api/admin/invoices")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("order.manage")
    public ApiResponse<List<InvoiceDtos.View>> list(@RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "100") int size) {
        TenantContext.Context context = TenantContext.require();
        Long storeId = permissions.currentStoreId(context.tenantId(), context.userId(), context.role());
        return ApiResponse.ok(service.list(context.tenantId(), storeId, page, size));
    }

    @PostMapping("/api/admin/invoices/{id}/issue")
    @PreAuthorize("hasRole('OWNER')")
    @RequirePermission("order.manage")
    public ApiResponse<InvoiceDtos.View> issue(@PathVariable Long id,
                                               @Valid @RequestBody InvoiceDtos.IssueRequest request) {
        TenantContext.Context context = TenantContext.require();
        service.assertStoreScope(context.tenantId(), id,
                permissions.currentStoreId(context.tenantId(), context.userId(), context.role()));
        return ApiResponse.ok(service.issue(context.tenantId(), id, request));
    }
}
