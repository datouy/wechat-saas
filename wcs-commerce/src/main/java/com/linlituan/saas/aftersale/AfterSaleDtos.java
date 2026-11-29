package com.linlituan.saas.aftersale;

import java.time.Instant;

public final class AfterSaleDtos {
    private AfterSaleDtos() {
    }

    public record CreateRequest(Long orderId, String type, String reason, Long desiredAmountCent) {
    }

    public record HandleRequest(boolean approved, String note) {
    }

    public record View(Long id, Long orderId, Long memberId, String type, String reason,
                       Long desiredAmountCent, String status, String handleNote,
                       Instant handledAt, Instant createdAt) {
        public static View from(AfterSale item) {
            return new View(item.getId(), item.getOrderId(), item.getMemberId(), item.getType(), item.getReason(),
                    item.getDesiredAmountCent(), item.getStatus(), item.getHandleNote(), item.getHandledAt(),
                    item.getCreatedAt());
        }
    }
}
