package com.linlituan.saas.cart;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public final class CartDtos {
    public static final int MAX_LINE_QUANTITY = 999;

    private CartDtos() {
    }

    public record AddRequest(@NotNull Long productId, Long skuId,
                             @Positive @Max(MAX_LINE_QUANTITY) Integer quantity) {
    }

    public record UpdateRequest(@Positive @Max(MAX_LINE_QUANTITY) Integer quantity, Long skuId) {
    }

    public record CartView(Long id, Long productId, Long skuId, String skuName, String productName, String imageUrl,
                           Long unitPriceCent, Integer quantity, Long subtotalCent,
                           Integer stock, Boolean onSale) {
    }
}
