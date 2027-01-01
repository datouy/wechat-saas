package com.linlituan.saas.shipping;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.RequirePermission;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class LogisticsController {
    private final LogisticsService service;
    private final WaybillService waybills;

    public LogisticsController(LogisticsService service, WaybillService waybills) {
        this.service = service;
        this.waybills = waybills;
    }

    @GetMapping("/api/member/orders/{orderId}/logistics")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<LogisticsService.TrackView>> memberTracks(@PathVariable Long orderId) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.listForMember(context.tenantId(), context.userId(), orderId));
    }

    @GetMapping("/api/admin/orders/{orderId}/logistics")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    @RequirePermission({"order.manage", "order.fulfill"})
    public ApiResponse<List<LogisticsService.TrackView>> adminTracks(@PathVariable Long orderId) {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId(), orderId));
    }

    @PostMapping("/api/admin/orders/{orderId}/logistics")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    @RequirePermission({"order.manage", "order.fulfill"})
    public ApiResponse<LogisticsService.TrackView> add(@PathVariable Long orderId,
                                                       @RequestBody LogisticsService.TrackRequest request) {
        return ApiResponse.ok(service.add(TenantContext.require().tenantId(), orderId, request));
    }

    @PostMapping("/api/admin/orders/{orderId}/logistics/sync")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    @RequirePermission({"order.manage", "order.fulfill"})
    public ApiResponse<List<LogisticsService.TrackView>> sync(@PathVariable Long orderId,
                                                               @RequestBody(required = false) LogisticsService.SyncRequest request) {
        return ApiResponse.ok(service.sync(TenantContext.require().tenantId(), orderId,
                request == null ? null : request.phone()));
    }

    @PostMapping("/api/admin/orders/{orderId}/waybill")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    @RequirePermission({"order.manage", "order.fulfill"})
    public ApiResponse<ShippingDtos.WaybillView> waybill(@PathVariable Long orderId,
                                                          @RequestBody ShippingDtos.WaybillRequest request) {
        return ApiResponse.ok(waybills.create(TenantContext.require().tenantId(), orderId, request));
    }
}
