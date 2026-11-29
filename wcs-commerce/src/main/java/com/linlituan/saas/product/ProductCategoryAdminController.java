package com.linlituan.saas.product;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/product-categories")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@com.linlituan.saas.common.RequirePermission("product.manage")
public class ProductCategoryAdminController {
    private final ProductCategoryService service;

    public ProductCategoryAdminController(ProductCategoryService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<ProductCategoryDtos.View>> list() {
        return ApiResponse.ok(service.tree(TenantContext.require().tenantId(), false));
    }

    @PostMapping
    public ApiResponse<ProductCategoryDtos.View> create(@Valid @RequestBody ProductCategoryDtos.Request request) {
        return ApiResponse.ok(service.create(TenantContext.require().tenantId(), request));
    }

    @PutMapping("/{id}")
    public ApiResponse<ProductCategoryDtos.View> update(@PathVariable Long id,
                                                        @Valid @RequestBody ProductCategoryDtos.Request request) {
        return ApiResponse.ok(service.update(TenantContext.require().tenantId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(TenantContext.require().tenantId(), id);
        return ApiResponse.ok(null);
    }
}
