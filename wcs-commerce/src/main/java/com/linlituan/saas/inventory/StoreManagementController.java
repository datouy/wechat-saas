package com.linlituan.saas.inventory;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.RequirePermission;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.security.PermissionService;
import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/store-operations")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
@RequirePermission("store.manage")
public class StoreManagementController {
    private final StoreManagementService service;
    private final PermissionService permissions;

    public StoreManagementController(StoreManagementService service, PermissionService permissions) {
        this.service = service;
        this.permissions = permissions;
    }

    @GetMapping("/stores")
    public ApiResponse<List<StoreManagementService.StoreView>> stores() {
        Long storeId = scopedStoreId();
        return ApiResponse.ok(service.stores(TenantContext.require().tenantId()).stream()
                .filter(item -> storeId == null || storeId.equals(item.id())).toList());
    }

    @PostMapping("/stores")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<StoreManagementService.StoreView> createStore(
            @RequestBody StoreManagementService.StoreRequest request) {
        return ApiResponse.ok(service.saveStore(TenantContext.require().tenantId(), null, request));
    }

    @PutMapping("/stores/{id}")
    @PreAuthorize("hasRole('OWNER')")
    public ApiResponse<StoreManagementService.StoreView> updateStore(
            @PathVariable Long id, @RequestBody StoreManagementService.StoreRequest request) {
        return ApiResponse.ok(service.saveStore(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/warehouses")
    public ApiResponse<List<StoreManagementService.WarehouseView>> warehouses(
            @RequestParam(required = false) Long storeId) {
        Long scoped = scopedStoreId();
        return ApiResponse.ok(service.warehouses(TenantContext.require().tenantId(),
                scoped == null ? storeId : scoped));
    }

    @PostMapping("/warehouses")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<StoreManagementService.WarehouseView> createWarehouse(
            @RequestBody StoreManagementService.WarehouseRequest request) {
        assertStore(request == null ? null : request.storeId());
        return ApiResponse.ok(service.saveWarehouse(TenantContext.require().tenantId(), null, request));
    }

    @PutMapping("/warehouses/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<StoreManagementService.WarehouseView> updateWarehouse(
            @PathVariable Long id, @RequestBody StoreManagementService.WarehouseRequest request) {
        assertStore(service.warehouseStoreId(TenantContext.require().tenantId(), id));
        assertStore(request == null ? null : request.storeId());
        return ApiResponse.ok(service.saveWarehouse(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/warehouses/{id}/stocks")
    public ApiResponse<List<StoreManagementService.StockView>> stocks(@PathVariable Long id) {
        assertStore(service.warehouseStoreId(TenantContext.require().tenantId(), id));
        return ApiResponse.ok(service.warehouseStocks(TenantContext.require().tenantId(), id));
    }

    @PutMapping("/warehouses/{id}/stocks")
    public ApiResponse<StoreManagementService.StockView> stock(
            @PathVariable Long id, @RequestBody StoreManagementService.StockRequest request) {
        assertStore(service.warehouseStoreId(TenantContext.require().tenantId(), id));
        return ApiResponse.ok(service.setStock(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/usage")
    public ApiResponse<TenantQuotaService.UsageView> usage() {
        return ApiResponse.ok(service.usage(TenantContext.require().tenantId()));
    }

    private Long scopedStoreId() {
        TenantContext.Context context = TenantContext.require();
        return permissions.currentStoreId(context.tenantId(), context.userId(), context.role());
    }

    private void assertStore(Long storeId) {
        Long scoped = scopedStoreId();
        if (scoped != null && !scoped.equals(storeId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "STORE_SCOPE", "无权操作其他门店仓库");
        }
    }
}
