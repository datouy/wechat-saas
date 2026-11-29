package com.linlituan.saas.order;

public interface GroupBuyPricingPort {
    Quote quote(Long tenantId, Long groupBuyId, Long memberId, Long productId);
    void attachOrder(Long tenantId, Long groupBuyId, Long memberId, Long orderId);

    record Quote(Long groupBuyId, Long productId, Long priceCent) {
    }
}
