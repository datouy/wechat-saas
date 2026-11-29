package com.linlituan.saas.promotion.seckill;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class SeckillController {
    private final SeckillOrderService service;

    public SeckillController(SeckillOrderService service) {
        this.service = service;
    }

    @PostMapping("/api/member/seckill/{activityId}/orders")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<SeckillDtos.RequestView> create(
            @PathVariable Long activityId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody SeckillDtos.OrderRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.enqueue(context.tenantId(), context.userId(), activityId,
                request, idempotencyKey));
    }

    @GetMapping("/api/member/seckill/requests/{requestNo}")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<SeckillDtos.RequestView> request(@PathVariable String requestNo) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.mine(context.tenantId(), context.userId(), requestNo));
    }

    @GetMapping("/api/admin/seckill/requests")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("marketing.manage")
    public ApiResponse<List<SeckillDtos.RequestView>> list() {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId()));
    }
}
