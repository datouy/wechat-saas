package com.linlituan.saas.cart;

public final class CartDtos {
    private CartDtos() {
    }

    public record AddRequest(Long productId, Integer quantity) {
    }

    public record UpdateRequest(Integer quantity) {
    }

    public record CartView(Long id, Long productId, String productName, String imageUrl,
                           Long unitPriceCent, Integer quantity, Long subtotalCent,
                           Integer stock, Boolean onSale) {
    }
}
