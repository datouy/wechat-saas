package com.linlituan.saas.aftersale;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/after-sales")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@com.linlituan.saas.common.RequirePermission("order.manage")
public class AfterSaleAdminController {
    private final AfterSaleService service;
    private final com.linlituan.saas.security.PermissionService permissions;

    public AfterSaleAdminController(AfterSaleService service,
                                    com.linlituan.saas.security.PermissionService permissions) {
        this.service = service;
        this.permissions = permissions;
    }

    @GetMapping
    public ApiResponse<List<AfterSaleDtos.View>> list(@RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "100") int size) {
        TenantContext.Context context = TenantContext.require();
        Long storeId = permissions.currentStoreId(context.tenantId(), context.userId(), context.role());
        return ApiResponse.ok(service.list(context.tenantId(), storeId, page, size));
    }

    @PostMapping("/{id}/handle")
    public ApiResponse<AfterSaleDtos.View> handle(@PathVariable Long id,
                                                  @RequestBody AfterSaleDtos.HandleRequest request) {
        TenantContext.Context context = TenantContext.require();
        assertScope(context, id);
        return ApiResponse.ok(service.handle(context.tenantId(), id, request));
    }

    @PostMapping("/{id}/receive-return")
    public ApiResponse<AfterSaleDtos.View> receiveReturn(@PathVariable Long id,
                                                         @RequestBody(required = false) AfterSaleDtos.ReceiveReturnRequest request) {
        TenantContext.Context context = TenantContext.require();
        assertScope(context, id);
        return ApiResponse.ok(service.receiveReturn(context.tenantId(), id,
                request == null ? null : request.note(), request == null ? null : request.restoreStock()));
    }

    @PostMapping("/{id}/retry-refund")
    public ApiResponse<AfterSaleDtos.View> retryRefund(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        assertScope(context, id);
        return ApiResponse.ok(service.retryRefund(context.tenantId(), id));
    }

    @PostMapping("/{id}/exchange-ship")
    public ApiResponse<AfterSaleDtos.View> shipExchange(@PathVariable Long id,
                                                        @Valid @RequestBody AfterSaleDtos.ShipExchangeRequest request) {
        TenantContext.Context context = TenantContext.require();
        assertScope(context, id);
        return ApiResponse.ok(service.shipExchange(context.tenantId(), id, request));
    }

    private void assertScope(TenantContext.Context context, Long id) {
        service.assertStoreScope(context.tenantId(), id,
                permissions.currentStoreId(context.tenantId(), context.userId(), context.role()));
    }
}
