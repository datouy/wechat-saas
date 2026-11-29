package com.linlituan.saas.cart;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CartService {
    private final CartItemRepository cart;
    private final ProductRepository products;
    private final MemberRepository members;

    public CartService(CartItemRepository cart, ProductRepository products, MemberRepository members) {
        this.cart = cart;
        this.products = products;
        this.members = members;
    }

    public List<CartDtos.CartView> list(Long tenantId, Long memberId) {
        List<CartItem> rows = cart.findByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId);
        if (rows.isEmpty()) return List.of();
        Map<Long, Product> productMap = products.findByIdInAndTenantId(
                        rows.stream().map(CartItem::getProductId).toList(), tenantId).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        return rows.stream().map(item -> toView(item, productMap.get(item.getProductId()))).toList();
    }

    @Transactional
    public CartDtos.CartView add(Long tenantId, Long memberId, CartDtos.AddRequest request) {
        if (request == null || request.productId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请选择商品");
        }
        members.findByIdAndTenantIdForUpdate(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "会员不存在"));
        Product product = products.findByIdAndTenantIdAndOnSaleTrue(request.productId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在或已下架"));
        int quantity = Math.max(1, request.quantity() == null ? 1 : request.quantity());
        CartItem item = cart.findByTenantIdAndMemberIdAndProductId(tenantId, memberId, product.getId())
                .orElseGet(CartItem::new);
        item.setTenantId(tenantId);
        item.setMemberId(memberId);
        item.setProductId(product.getId());
        int target = quantity + (item.getId() == null ? 0 : item.getQuantity());
        if (target > product.getStock()) {
            throw new ApiException(HttpStatus.CONFLICT, "STOCK_SHORTAGE", "库存不足");
        }
        item.setQuantity(target);
        return toView(cart.save(item), product);
    }

    @Transactional
    public CartDtos.CartView update(Long tenantId, Long memberId, Long id, CartDtos.UpdateRequest request) {
        CartItem item = requireItem(tenantId, memberId, id);
        Product product = products.findByIdAndTenantIdAndOnSaleTrue(item.getProductId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "PRODUCT_OFFLINE", "商品已下架"));
        int quantity = request == null || request.quantity() == null ? 1 : Math.max(1, request.quantity());
        if (quantity > product.getStock()) {
            throw new ApiException(HttpStatus.CONFLICT, "STOCK_SHORTAGE", "库存不足");
        }
        item.setQuantity(quantity);
        return toView(cart.save(item), product);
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

    private CartDtos.CartView toView(CartItem item, Product product) {
        String name = product == null ? "商品已删除" : product.getName();
        long price = product == null ? 0 : product.getPriceCent();
        return new CartDtos.CartView(item.getId(), item.getProductId(), name,
                product == null ? "" : product.getImageUrl(), price, item.getQuantity(),
                price * item.getQuantity(), product == null ? 0 : product.getStock(),
                product != null && Boolean.TRUE.equals(product.getOnSale()));
    }
}
