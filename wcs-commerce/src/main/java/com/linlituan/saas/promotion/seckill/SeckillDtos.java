package com.linlituan.saas.promotion.seckill;

import java.time.Instant;

public final class SeckillDtos {
    private SeckillDtos() {
    }

    public record OrderRequest(Integer quantity, String deliveryType, Long pickupPointId,
                               Long addressId, Long couponId, String remark) {
    }

    public record RequestView(Long id, String requestNo, Long activityId, Long memberId,
                              String status, Long orderId, String errorMessage,
                              Instant createdAt, Instant updatedAt) {
        public static RequestView from(SeckillOrderRequest request) {
            return new RequestView(request.getId(), request.getRequestNo(), request.getActivityId(),
                    request.getMemberId(), request.getStatus(), request.getOrderId(),
                    request.getErrorMessage(), request.getCreatedAt(), request.getUpdatedAt());
        }
    }
}
