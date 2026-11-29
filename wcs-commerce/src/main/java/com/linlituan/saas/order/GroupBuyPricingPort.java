package com.linlituan.saas.order;

public interface GroupBuyPricingPort {
    Quote quote(Long tenantId, Long groupBuyId, Long sessionId, Long memberId, Long productId, Long skuId);
    void attachOrder(Long tenantId, Long groupBuyId, Long sessionId, Long memberId, Long orderId, String orderNo);

    record Quote(Long groupBuyId, Long sessionId, Long productId, Long skuId, Long priceCent) {
    }
}
