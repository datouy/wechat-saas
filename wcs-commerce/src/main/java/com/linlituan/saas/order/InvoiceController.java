package com.linlituan.saas.order;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class InvoiceController {
    private final InvoiceService service;

    public InvoiceController(InvoiceService service) {
        this.service = service;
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
    public ApiResponse<List<InvoiceDtos.View>> list() {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId()));
    }

    @PostMapping("/api/admin/invoices/{id}/issue")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<InvoiceDtos.View> issue(@PathVariable Long id,
                                               @Valid @RequestBody InvoiceDtos.IssueRequest request) {
        return ApiResponse.ok(service.issue(TenantContext.require().tenantId(), id, request));
    }
}
