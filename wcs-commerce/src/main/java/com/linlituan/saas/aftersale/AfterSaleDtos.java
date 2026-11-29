package com.linlituan.saas.aftersale;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public final class AfterSaleDtos {
    private AfterSaleDtos() {
    }

    public record CreateRequest(Long orderId, String type, String reason, Long desiredAmountCent) {
    }

    public record HandleRequest(boolean approved, String note) {
    }

    public record ReturnShipmentRequest(@NotBlank(message = "请选择物流公司") String company,
                                        @NotBlank(message = "请输入退货物流单号") String trackingNo) {
    }

    public record ReceiveReturnRequest(String note) {
    }

    public record ShipExchangeRequest(@NotBlank(message = "请选择换货物流公司") String company,
                                      @NotBlank(message = "请输入换货物流单号") String trackingNo) {
    }

    public record View(Long id, Long orderId, Long memberId, String type, String reason,
                       Long desiredAmountCent, String status, String handleNote,
                       Instant handledAt, Instant slaDeadline, boolean overdue,
                       String returnCompany, String returnTrackingNo, Instant returnedAt,
                       Instant receivedAt, String exchangeCompany, String exchangeTrackingNo,
                       Instant exchangeShippedAt, Instant exchangedAt, Instant createdAt) {
        public static View from(AfterSale item) {
            boolean overdue = Boolean.TRUE.equals(item.getSlaBreached())
                    || item.getSlaDeadline() != null && item.getSlaDeadline().isBefore(Instant.now())
                    && !java.util.Set.of("APPROVED", "REJECTED", "CANCELLED", "RECEIVED", "EXCHANGED")
                    .contains(item.getStatus());
            return new View(item.getId(), item.getOrderId(), item.getMemberId(), item.getType(), item.getReason(),
                    item.getDesiredAmountCent(), item.getStatus(), item.getHandleNote(), item.getHandledAt(),
                    item.getSlaDeadline(), overdue, item.getReturnCompany(), item.getReturnTrackingNo(),
                    item.getReturnedAt(), item.getReceivedAt(), item.getExchangeCompany(),
                    item.getExchangeTrackingNo(), item.getExchangeShippedAt(), item.getExchangedAt(),
                    item.getCreatedAt());
        }
    }
}
