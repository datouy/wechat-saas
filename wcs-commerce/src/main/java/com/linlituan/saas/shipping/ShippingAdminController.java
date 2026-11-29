package com.linlituan.saas.shipping;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/shipping-templates")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@com.linlituan.saas.common.RequirePermission("order.manage")
public class ShippingAdminController {
    private final ShippingService service;

    public ShippingAdminController(ShippingService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<ShippingDtos.View>> list() {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId()));
    }

    @PostMapping
    public ApiResponse<ShippingDtos.View> create(@RequestBody ShippingDtos.TemplateRequest request) {
        return ApiResponse.ok(service.save(TenantContext.require().tenantId(), null, request));
    }

    @PutMapping("/{id}")
    public ApiResponse<ShippingDtos.View> update(@PathVariable Long id,
                                                 @RequestBody ShippingDtos.TemplateRequest request) {
        return ApiResponse.ok(service.save(TenantContext.require().tenantId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(TenantContext.require().tenantId(), id);
        return ApiResponse.ok(null);
    }
}
