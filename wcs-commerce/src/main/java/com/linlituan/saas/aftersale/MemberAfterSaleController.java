package com.linlituan.saas.aftersale;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/member/after-sales")
@PreAuthorize("hasRole('MEMBER')")
public class MemberAfterSaleController {
    private final AfterSaleService service;

    public MemberAfterSaleController(AfterSaleService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<AfterSaleDtos.View>> list() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.mine(context.tenantId(), context.userId()));
    }

    @PostMapping
    public ApiResponse<AfterSaleDtos.View> create(@RequestBody AfterSaleDtos.CreateRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.create(context.tenantId(), context.userId(), request));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<AfterSaleDtos.View> cancel(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.cancel(context.tenantId(), context.userId(), id));
    }
}
