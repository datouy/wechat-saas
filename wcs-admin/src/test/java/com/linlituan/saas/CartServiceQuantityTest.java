package com.linlituan.saas;

import com.linlituan.saas.cart.CartDtos;
import com.linlituan.saas.cart.CartItem;
import com.linlituan.saas.cart.CartItemRepository;
import com.linlituan.saas.cart.CartService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductBehaviorService;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.product.ProductSku;
import com.linlituan.saas.product.ProductSkuRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CartServiceQuantityTest {
    private final CartItemRepository cart = mock(CartItemRepository.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final ProductSkuRepository skus = mock(ProductSkuRepository.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final ProductBehaviorService behavior = mock(ProductBehaviorService.class);
    private final CartService service = new CartService(cart, products, skus, members, behavior);

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 1000, Integer.MAX_VALUE})
    void invalidAddQuantityIsRejectedBeforeRepositoryAccess(int quantity) {
        ApiException error = assertThrows(ApiException.class,
                () -> service.add(1L, 2L, new CartDtos.AddRequest(10L, 20L, quantity)));

        assertEquals("VALIDATION", error.getCode());
        verifyNoInteractions(cart, products, skus, members, behavior);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 1000, Integer.MAX_VALUE})
    void invalidUpdateQuantityIsRejectedBeforeRepositoryAccess(int quantity) {
        ApiException error = assertThrows(ApiException.class,
                () -> service.update(1L, 2L, 3L, new CartDtos.UpdateRequest(quantity, 20L)));

        assertEquals("VALIDATION", error.getCode());
        verifyNoInteractions(cart, products, skus, members, behavior);
    }

    @Test
    void accumulatedQuantityCanReachButNotExceedLimit() {
        Product product = mock(Product.class);
        when(product.getId()).thenReturn(10L);
        when(product.getName()).thenReturn("测试商品");
        when(product.getImageUrl()).thenReturn("");
        when(product.getOnSale()).thenReturn(true);
        ProductSku sku = mock(ProductSku.class);
        when(sku.getId()).thenReturn(20L);
        when(sku.getSpecName()).thenReturn("默认规格");
        when(sku.getPriceCent()).thenReturn(100L);
        when(sku.getStock()).thenReturn(Integer.MAX_VALUE);
        when(sku.getEnabled()).thenReturn(true);
        when(members.findByIdAndTenantIdForUpdate(2L, 1L)).thenReturn(Optional.of(new Member()));
        when(products.findByIdAndTenantIdAndOnSaleTrue(10L, 1L)).thenReturn(Optional.of(product));
        when(skus.findFirstByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(1L, 10L))
                .thenReturn(Optional.of(sku));

        CartItem item = new CartItem();
        item.setId(30L);
        item.setQuantity(998);
        when(cart.findByTenantIdAndMemberIdAndSkuId(1L, 2L, 20L)).thenReturn(Optional.of(item));
        when(cart.save(item)).thenReturn(item);

        CartDtos.CartView accepted = service.add(1L, 2L, new CartDtos.AddRequest(10L, null, 1));
        assertEquals(CartDtos.MAX_LINE_QUANTITY, accepted.quantity());

        item.setQuantity(999);
        ApiException rejected = assertThrows(ApiException.class,
                () -> service.add(1L, 2L, new CartDtos.AddRequest(10L, null, 1)));
        assertEquals("VALIDATION", rejected.getCode());
        verify(cart, never()).save(argThat(saved -> saved.getQuantity() > CartDtos.MAX_LINE_QUANTITY));
    }
}
