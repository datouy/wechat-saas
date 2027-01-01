package com.linlituan.saas.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class MemberOrderDtos {
    private MemberOrderDtos() {
    }

    public record ItemRequest(@NotNull(message = "请选择商品") Long productId, Long skuId,
                              @Min(value = 1, message = "商品数量至少为 1")
                              @Max(value = 999, message = "单个商品最多购买 999 件") int quantity) {
    }

    public record CreateRequest(@NotEmpty(message = "订单商品不能为空")
                                @Size(max = 50, message = "单个订单最多包含 50 种商品")
                                List<@Valid @NotNull(message = "订单商品不能为空") ItemRequest> items,
                                @Size(max = 200, message = "订单备注最多 200 个字符") String remark,
                                Long couponId, Long groupBuyId,
                                String deliveryType, Long pickupPointId, Long addressId,
                                Long groupBuySessionId) {
    }

    public record QuoteItem(Long productId, String productName, String imageUrl, Long skuId, String skuName,
                            Long originalUnitPriceCent, Long unitPriceCent, int quantity, Long subtotalCent) {
    }

    public record QuoteView(List<QuoteItem> items, Long goodsAmountCent, Long priceDiscountCent,
                            Long couponAmountCent, Long fullReductionDiscountCent, Long memberDiscountCent,
                            Long discountAmountCent, Long shippingFeeCent, Long payAmountCent,
                            String deliveryType, String pickupPointName, String pickupAddress,
                            String deliveryAddress) {
    }
}

