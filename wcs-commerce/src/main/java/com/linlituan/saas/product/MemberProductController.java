package com.linlituan.saas.product;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.PageResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/member/products")
@PreAuthorize("hasRole('MEMBER')")
public class MemberProductController {
    private final ProductRepository products;

    public MemberProductController(ProductRepository products) {
        this.products = products;
    }

    @GetMapping
    public ApiResponse<PageResponse<ProductDtos.ProductView>> list(@RequestParam(required = false) String keyword,
                                                           @RequestParam(defaultValue = "1") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        Long tenantId = TenantContext.require().tenantId();
        PageRequest pageable = PageRequest.of(Math.max(0, page - 1), Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Product> result = keyword == null || keyword.isBlank()
                ? products.findByTenantIdAndOnSaleTrueOrderByCreatedAtDesc(tenantId, pageable)
                : products.findByTenantIdAndOnSaleTrueAndNameContainingIgnoreCaseOrderByCreatedAtDesc(
                        tenantId, keyword.trim(), pageable);
        Page<ProductDtos.ProductView> mapped = result.map(this::toView);
        return ApiResponse.ok(PageResponse.of(mapped.getContent(), mapped.getTotalElements(),
                mapped.getTotalPages(), mapped.getNumber(), mapped.getSize()));
    }

    @GetMapping("/{id}")
    public ApiResponse<ProductDtos.ProductView> detail(@PathVariable Long id) {
        Product product = products.findByIdAndTenantIdAndOnSaleTrue(id, TenantContext.require().tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在或已下架"));
        return ApiResponse.ok(toView(product));
    }

    private ProductDtos.ProductView toView(Product product) {
        return new ProductDtos.ProductView(product.getId(), product.getName(), product.getDescription(),
                product.getImageUrl(), product.getCategoryId(), product.getPriceCent(), product.getOriginalPriceCent(),
                product.getStock(), product.getSales(), product.getOnSale(), product.getCreatedAt());
    }
}
