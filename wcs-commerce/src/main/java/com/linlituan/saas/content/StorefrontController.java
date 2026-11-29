package com.linlituan.saas.content;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class StorefrontController {
    private final StorefrontService service;

    public StorefrontController(StorefrontService service) { this.service = service; }

    @GetMapping("/api/member/storefront")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<StorefrontService.Storefront> home() {
        return ApiResponse.ok(service.home(TenantContext.require().tenantId()));
    }

    @GetMapping("/api/member/store-pages/{slug}")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<StorePage> page(@PathVariable String slug) {
        return ApiResponse.ok(service.publishedPage(TenantContext.require().tenantId(), slug));
    }

    @GetMapping("/api/member/content-posts/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<ContentPost> post(@PathVariable Long id) {
        return ApiResponse.ok(service.publishedPost(TenantContext.require().tenantId(), id));
    }

    @GetMapping("/api/admin/store-banners")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("storefront.manage")
    public ApiResponse<List<StoreBanner>> banners() { return ApiResponse.ok(service.banners(TenantContext.require().tenantId())); }

    @PostMapping("/api/admin/store-banners")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("storefront.manage")
    public ApiResponse<StoreBanner> createBanner(@RequestBody StorefrontService.BannerRequest request) {
        return ApiResponse.ok(service.saveBanner(TenantContext.require().tenantId(), null, request));
    }

    @PutMapping("/api/admin/store-banners/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("storefront.manage")
    public ApiResponse<StoreBanner> updateBanner(@PathVariable Long id,
                                                 @RequestBody StorefrontService.BannerRequest request) {
        return ApiResponse.ok(service.saveBanner(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/api/admin/store-pages")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("storefront.manage")
    public ApiResponse<List<StorePage>> pages() { return ApiResponse.ok(service.pages(TenantContext.require().tenantId())); }

    @PostMapping("/api/admin/store-pages")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("storefront.manage")
    public ApiResponse<StorePage> createPage(@RequestBody StorefrontService.PageRequest request) {
        return ApiResponse.ok(service.savePage(TenantContext.require().tenantId(), null, request));
    }

    @PutMapping("/api/admin/store-pages/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("storefront.manage")
    public ApiResponse<StorePage> updatePage(@PathVariable Long id,
                                             @RequestBody StorefrontService.PageRequest request) {
        return ApiResponse.ok(service.savePage(TenantContext.require().tenantId(), id, request));
    }

    @GetMapping("/api/admin/content-posts")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("storefront.manage")
    public ApiResponse<List<ContentPost>> posts() { return ApiResponse.ok(service.posts(TenantContext.require().tenantId())); }

    @PostMapping("/api/admin/content-posts")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("storefront.manage")
    public ApiResponse<ContentPost> createPost(@RequestBody StorefrontService.PostRequest request) {
        return ApiResponse.ok(service.savePost(TenantContext.require().tenantId(), null, request));
    }

    @PutMapping("/api/admin/content-posts/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission("storefront.manage")
    public ApiResponse<ContentPost> updatePost(@PathVariable Long id,
                                               @RequestBody StorefrontService.PostRequest request) {
        return ApiResponse.ok(service.savePost(TenantContext.require().tenantId(), id, request));
    }
}
