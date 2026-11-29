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

    public AfterSaleAdminController(AfterSaleService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<AfterSaleDtos.View>> list() {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId()));
    }

    @PostMapping("/{id}/handle")
    public ApiResponse<AfterSaleDtos.View> handle(@PathVariable Long id,
                                                  @RequestBody AfterSaleDtos.HandleRequest request) {
        return ApiResponse.ok(service.handle(TenantContext.require().tenantId(), id, request));
    }

    @PostMapping("/{id}/receive-return")
    public ApiResponse<AfterSaleDtos.View> receiveReturn(@PathVariable Long id,
                                                         @RequestBody(required = false) AfterSaleDtos.ReceiveReturnRequest request) {
        return ApiResponse.ok(service.receiveReturn(TenantContext.require().tenantId(), id,
                request == null ? null : request.note()));
    }

    @PostMapping("/{id}/exchange-ship")
    public ApiResponse<AfterSaleDtos.View> shipExchange(@PathVariable Long id,
                                                        @Valid @RequestBody AfterSaleDtos.ShipExchangeRequest request) {
        return ApiResponse.ok(service.shipExchange(TenantContext.require().tenantId(), id, request));
    }
}
