package com.linlituan.saas.product;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.RequirePermission;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class ReviewController {
    private final ProductReviewService service;

    public ReviewController(ProductReviewService service) {
        this.service = service;
    }

    @GetMapping("/api/member/products/{productId}/reviews")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<ReviewDtos.View>> approved(@PathVariable Long productId) {
        return ApiResponse.ok(service.approved(TenantContext.require().tenantId(), productId));
    }

    @PostMapping("/api/member/reviews")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<ReviewDtos.View> create(@Valid @RequestBody ReviewDtos.CreateRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.create(context.tenantId(), context.userId(), request));
    }

    @GetMapping("/api/admin/reviews")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("product.manage")
    public ApiResponse<List<ReviewDtos.View>> adminList(@RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "100") int size) {
        return ApiResponse.ok(service.adminList(TenantContext.require().tenantId(), page, size));
    }

    @PostMapping("/api/admin/reviews/{id}/moderate")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("product.manage")
    public ApiResponse<ReviewDtos.View> moderate(@PathVariable Long id,
                                                 @RequestBody ReviewDtos.ModerateRequest request) {
        return ApiResponse.ok(service.moderate(TenantContext.require().tenantId(), id, request.status()));
    }

    @PostMapping("/api/admin/reviews/{id}/reply")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @RequirePermission("product.manage")
    public ApiResponse<ReviewDtos.View> reply(@PathVariable Long id,
                                              @Valid @RequestBody ReviewDtos.ReplyRequest request) {
        return ApiResponse.ok(service.reply(TenantContext.require().tenantId(), id, request.content()));
    }
}
