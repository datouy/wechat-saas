package com.linlituan.saas.cart;

public final class CartDtos {
    private CartDtos() {
    }

    public record AddRequest(Long productId, Long skuId, Integer quantity) {
    }

    public record UpdateRequest(Integer quantity, Long skuId) {
    }

    public record CartView(Long id, Long productId, Long skuId, String skuName, String productName, String imageUrl,
                           Long unitPriceCent, Integer quantity, Long subtotalCent,
                           Integer stock, Boolean onSale) {
    }
}
