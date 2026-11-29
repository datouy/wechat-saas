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
    private final ProductService service;
    private final ProductSearchService search;
    private final ProductBehaviorService behavior;

    public MemberProductController(ProductService service, ProductSearchService search,
                                   ProductBehaviorService behavior) {
        this.service = service;
        this.search = search;
        this.behavior = behavior;
    }

    @GetMapping
    public ApiResponse<PageResponse<ProductDtos.ProductView>> list(@RequestParam(required = false) String keyword,
                                                           @RequestParam(defaultValue = "1") int page,
                                                           @RequestParam(required = false) Long categoryId,
                                                           @RequestParam(defaultValue = "sales_desc") String sort,
                                                           @RequestParam(defaultValue = "20") int size) {
        Long tenantId = TenantContext.require().tenantId();
        return ApiResponse.ok(search.search(tenantId, keyword, categoryId, sort, page, size,
                false, true, false));
    }

    @GetMapping("/{id}")
    public ApiResponse<ProductDtos.ProductView> detail(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        Product product = service.requireOnSale(context.tenantId(), id);
        behavior.recordView(context.tenantId(), context.userId(), product.getId(), null);
        return ApiResponse.ok(service.detailView(product));
    }
}
