package com.linlituan.saas.product;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/member/product-categories")
@PreAuthorize("hasRole('MEMBER')")
public class MemberProductCategoryController {
    private final ProductCategoryService service;

    public MemberProductCategoryController(ProductCategoryService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<ProductCategoryDtos.View>> list() {
        return ApiResponse.ok(service.tree(TenantContext.require().tenantId(), true));
    }
}
