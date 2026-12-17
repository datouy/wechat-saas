package com.linlituan.saas.tenant;

import com.linlituan.saas.common.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/platform")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class TenantSubscriptionController {
    private final ServicePlanService plans;
    private final TenantSubscriptionService subscriptions;

    public TenantSubscriptionController(ServicePlanService plans, TenantSubscriptionService subscriptions) {
        this.plans = plans;
        this.subscriptions = subscriptions;
    }

    @GetMapping("/service-plans")
    public ApiResponse<List<ServicePlanService.View>> plans(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return ApiResponse.ok(plans.list(includeInactive));
    }

    @PutMapping("/service-plans/{code}")
    public ApiResponse<ServicePlanService.View> upsertPlan(@PathVariable String code,
                                                           @RequestBody ServicePlanService.UpsertRequest request) {
        return ApiResponse.ok(plans.upsert(code, request));
    }

    @GetMapping("/tenants/{tenantId}/subscription")
    public ApiResponse<TenantSubscriptionService.View> subscription(@PathVariable Long tenantId) {
        return ApiResponse.ok(subscriptions.view(tenantId));
    }

    @PatchMapping("/tenants/{tenantId}/subscription/auto-renew")
    public ApiResponse<TenantSubscriptionService.View> autoRenew(@PathVariable Long tenantId,
                                                                 @RequestBody AutoRenewRequest request) {
        return ApiResponse.ok(subscriptions.setAutoRenew(tenantId, Boolean.TRUE.equals(request.enabled())));
    }

    @GetMapping("/tenants/{tenantId}/subscription/invoices")
    public ApiResponse<List<TenantSubscriptionService.InvoiceView>> invoices(@PathVariable Long tenantId) {
        return ApiResponse.ok(subscriptions.invoiceList(tenantId));
    }

    @PostMapping("/tenants/{tenantId}/subscription/invoices")
    public ApiResponse<TenantSubscriptionService.InvoiceView> issueInvoice(
            @PathVariable Long tenantId, @RequestBody TenantSubscriptionService.IssueInvoiceRequest request) {
        return ApiResponse.ok(subscriptions.issueRenewalInvoice(tenantId, request));
    }

    @PostMapping("/tenants/{tenantId}/subscription/invoices/{invoiceId}/pay")
    public ApiResponse<TenantSubscriptionService.InvoiceView> payInvoice(
            @PathVariable Long tenantId, @PathVariable Long invoiceId,
            @RequestBody(required = false) TenantSubscriptionService.InvoicePaymentRequest request) {
        return ApiResponse.ok(subscriptions.markInvoicePaid(tenantId, invoiceId, request));
    }

    public record AutoRenewRequest(Boolean enabled) { }
}
