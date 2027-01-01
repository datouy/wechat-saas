package com.linlituan.saas.product;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Service
public class ProductFavoriteService {
    private final ProductFavoriteRepository favorites;
    private final ProductRepository products;
    private final ProductService productService;

    ProductFavoriteService(ProductFavoriteRepository favorites, ProductRepository products,
                           ProductService productService) {
        this.favorites = favorites;
        this.products = products;
        this.productService = productService;
    }

    public List<ProductDtos.ProductView> list(Long tenantId, Long memberId) {
        return favorites.findByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId).stream()
                .map(item -> products.findByIdAndTenantId(item.getProductId(), tenantId).orElse(null))
                .filter(java.util.Objects::nonNull).map(productService::summaryView).toList();
    }

    @Transactional
    public void add(Long tenantId, Long memberId, Long productId) {
        // Serialize double taps on the product's favorite unique key.
        products.findByIdAndTenantIdForUpdate(productId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在"));
        if (favorites.findByTenantIdAndMemberIdAndProductId(tenantId, memberId, productId).isEmpty()) {
            ProductFavorite favorite = new ProductFavorite();
            favorite.setTenantId(tenantId);
            favorite.setMemberId(memberId);
            favorite.setProductId(productId);
            favorites.save(favorite);
        }
    }

    @Transactional
    public void remove(Long tenantId, Long memberId, Long productId) {
        products.findByIdAndTenantIdForUpdate(productId, tenantId);
        favorites.findByTenantIdAndMemberIdAndProductId(tenantId, memberId, productId)
                .ifPresent(favorites::delete);
    }
}

@RestController
@RequestMapping("/api/member/favorites")
@PreAuthorize("hasRole('MEMBER')")
class ProductFavoriteController {
    private final ProductFavoriteService service;

    ProductFavoriteController(ProductFavoriteService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<ProductDtos.ProductView>> list() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.list(context.tenantId(), context.userId()));
    }

    @PostMapping("/{productId}")
    public ApiResponse<Void> add(@PathVariable Long productId) {
        TenantContext.Context context = TenantContext.require();
        service.add(context.tenantId(), context.userId(), productId);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/{productId}")
    public ApiResponse<Void> remove(@PathVariable Long productId) {
        TenantContext.Context context = TenantContext.require();
        service.remove(context.tenantId(), context.userId(), productId);
        return ApiResponse.ok(null);
    }
}
