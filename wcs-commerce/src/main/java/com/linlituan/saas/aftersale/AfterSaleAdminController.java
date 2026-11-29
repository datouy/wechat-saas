package com.linlituan.saas.aftersale;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/after-sales")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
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
}
