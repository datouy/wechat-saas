package com.linlituan.saas.finance;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@com.linlituan.saas.common.RequirePermission("finance.manage")
public class ReconciliationController {
    private final PaymentReconciliationService service;

    public ReconciliationController(PaymentReconciliationService service) { this.service = service; }

    @GetMapping("/api/admin/finance/reconciliation")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<PaymentReconciliationService.DailyReconciliation>> daily(
            @RequestParam(defaultValue = "30") int days) {
        return ApiResponse.ok(service.daily(TenantContext.require().tenantId(), days));
    }

    @GetMapping("/api/admin/finance/reconciliation/summary")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<PaymentReconciliationService.ReconciliationSummary> summary(
            @RequestParam(defaultValue = "30") int days) {
        return ApiResponse.ok(service.summary(TenantContext.require().tenantId(), days));
    }

    @GetMapping("/api/admin/finance/transactions")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<GatewayTransaction>> raw(@RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "100") int size) {
        return ApiResponse.ok(service.raw(TenantContext.require().tenantId(), page, size));
    }

    @GetMapping("/api/admin/finance/reconciliation/discrepancies")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<PaymentReconciliationService.DiscrepancyOrder>> discrepancies(
            @RequestParam(defaultValue = "30") int days) {
        return ApiResponse.ok(service.discrepancies(TenantContext.require().tenantId(), days));
    }
}
