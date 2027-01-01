package com.linlituan.saas.cart;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.product.ProductSku;
import com.linlituan.saas.product.ProductSkuRepository;
import com.linlituan.saas.product.ProductBehaviorService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class CartService {
    private final CartItemRepository cart;
    private final ProductRepository products;
    private final ProductSkuRepository skus;
    private final MemberRepository members;
    private final ProductBehaviorService behavior;

    public CartService(CartItemRepository cart, ProductRepository products,
                       ProductSkuRepository skus, MemberRepository members,
                       ProductBehaviorService behavior) {
        this.cart = cart;
        this.products = products;
        this.skus = skus;
        this.members = members;
        this.behavior = behavior;
    }

    public List<CartDtos.CartView> list(Long tenantId, Long memberId) {
        List<CartItem> rows = cart.findByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId);
        if (rows.isEmpty()) return List.of();
        Map<Long, Product> productMap = new HashMap<>();
        products.findByIdInAndTenantId(rows.stream().map(CartItem::getProductId).distinct().toList(), tenantId)
                .forEach(product -> productMap.put(product.getId(), product));
        Map<Long, ProductSku> skuMap = new HashMap<>();
        for (Product product : productMap.values()) {
            skus.findByTenantIdAndProductIdOrderByIdAsc(tenantId, product.getId())
                    .forEach(sku -> skuMap.put(sku.getId(), sku));
        }
        return rows.stream().map(item -> toView(item, productMap.get(item.getProductId()),
                skuMap.get(item.getSkuId()))).toList();
    }

    @Transactional
    public CartDtos.CartView add(Long tenantId, Long memberId, CartDtos.AddRequest request) {
        if (request == null || request.productId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请选择商品");
        }
        int quantity = validatedQuantity(request.quantity());
        members.findByIdAndTenantIdForUpdate(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "会员不存在"));
        Product product = products.findByIdAndTenantIdForUpdate(request.productId(), tenantId)
                .filter(item -> Boolean.TRUE.equals(item.getOnSale()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在或已下架"));
        ProductSku sku = resolveSku(tenantId, product, request.skuId());
        CartItem item = cart.findByTenantIdAndMemberIdAndSkuId(tenantId, memberId, sku.getId())
                .orElseGet(CartItem::new);
        item.setTenantId(tenantId);
        item.setMemberId(memberId);
        item.setProductId(product.getId());
        item.setSkuId(sku.getId());
        long currentQuantity = item.getId() == null ? 0L : item.getQuantity();
        long target = (long) quantity + currentQuantity;
        if (target > CartDtos.MAX_LINE_QUANTITY) throw invalidQuantity();
        if (target > sku.getStock()) throw new ApiException(HttpStatus.CONFLICT, "STOCK_SHORTAGE", "SKU 库存不足");
        item.setQuantity((int) target);
        CartItem saved = cart.save(item);
        behavior.recordCartAdd(tenantId, memberId, product.getId(), sku.getId(), quantity);
        return toView(saved, product, sku);
    }

    @Transactional
    public CartDtos.CartView update(Long tenantId, Long memberId, Long id, CartDtos.UpdateRequest request) {
        int quantity = validatedQuantity(request == null ? null : request.quantity());
        CartItem item = requireItem(tenantId, memberId, id);
        Product product = products.findByIdAndTenantIdAndOnSaleTrue(item.getProductId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "PRODUCT_OFFLINE", "商品已下架"));
        ProductSku sku = request != null && request.skuId() != null
                ? resolveSku(tenantId, product, request.skuId()) : requireSku(tenantId, product, item.getSkuId());
        if (quantity > sku.getStock()) throw new ApiException(HttpStatus.CONFLICT, "STOCK_SHORTAGE", "SKU 库存不足");
        if (!sku.getId().equals(item.getSkuId())) {
            cart.findByTenantIdAndMemberIdAndSkuId(tenantId, memberId, sku.getId()).ifPresent(existing -> {
                throw new ApiException(HttpStatus.CONFLICT, "CART_SKU_EXISTS", "该规格已在购物车中");
            });
        }
        item.setSkuId(sku.getId());
        item.setQuantity(quantity);
        return toView(cart.save(item), product, sku);
    }

    @Transactional
    public void remove(Long tenantId, Long memberId, Long id) {
        cart.delete(requireItem(tenantId, memberId, id));
    }

    @Transactional
    public void clear(Long tenantId, Long memberId) {
        cart.deleteByTenantIdAndMemberId(tenantId, memberId);
    }

    private CartItem requireItem(Long tenantId, Long memberId, Long id) {
        return cart.findByIdAndTenantIdAndMemberId(id, tenantId, memberId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "购物车商品不存在"));
    }

    private int validatedQuantity(Integer quantity) {
        if (quantity == null) return 1;
        if (quantity < 1 || quantity > CartDtos.MAX_LINE_QUANTITY) throw invalidQuantity();
        return quantity;
    }

    private ApiException invalidQuantity() {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION",
                "商品数量必须在 1 到 " + CartDtos.MAX_LINE_QUANTITY + " 之间");
    }

    private ProductSku resolveSku(Long tenantId, Product product, Long skuId) {
        if (skuId == null) {
            return skus.findFirstByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(tenantId, product.getId())
                    .orElseGet(() -> createDefaultSku(product));
        }
        return requireSku(tenantId, product, skuId);
    }

    private ProductSku requireSku(Long tenantId, Product product, Long skuId) {
        if (skuId == null) return resolveSku(tenantId, product, null);
        return skus.findByIdAndTenantIdAndProductId(skuId, tenantId, product.getId())
                .filter(sku -> Boolean.TRUE.equals(sku.getEnabled()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "SKU_INVALID", "商品规格不存在"));
    }

    private ProductSku createDefaultSku(Product product) {
        ProductSku sku = new ProductSku();
        sku.setTenantId(product.getTenantId());
        sku.setProductId(product.getId());
        sku.setSkuCode("DEFAULT-" + product.getId());
        sku.setSpecJson("{}");
        sku.setSpecName("默认规格");
        sku.setPriceCent(product.getPriceCent());
        sku.setOriginalPriceCent(product.getOriginalPriceCent());
        sku.setStock(product.getStock());
        sku.setSales(product.getSales());
        sku.setImageUrl(product.getImageUrl());
        sku.setEnabled(true);
        return skus.save(sku);
    }

    private CartDtos.CartView toView(CartItem item, Product product, ProductSku sku) {
        String name = product == null ? "商品已删除" : product.getName();
        long price = sku == null ? (product == null ? 0 : product.getPriceCent()) : sku.getPriceCent();
        int stock = sku == null ? (product == null ? 0 : product.getStock()) : sku.getStock();
        return new CartDtos.CartView(item.getId(), item.getProductId(), item.getSkuId(),
                sku == null ? "默认规格" : sku.getSpecName(), name, product == null ? "" : product.getImageUrl(),
                price, item.getQuantity(), price * item.getQuantity(), stock,
                product != null && sku != null && Boolean.TRUE.equals(product.getOnSale())
                        && Boolean.TRUE.equals(sku.getEnabled()));
    }
}
