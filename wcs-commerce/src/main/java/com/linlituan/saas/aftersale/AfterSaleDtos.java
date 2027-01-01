package com.linlituan.saas.aftersale;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

public final class AfterSaleDtos {
    private AfterSaleDtos() {
    }

    public record CreateRequest(Long orderId, Long orderItemId, String type, String reason,
                                Long desiredAmountCent, List<Long> evidenceAssetIds) { }

    public record HandleRequest(boolean approved, String note, Boolean restoreStock) {
        public HandleRequest(boolean approved, String note) {
            this(approved, note, null);
        }
    }

    public record ReturnShipmentRequest(@NotBlank(message = "请选择物流公司") @Size(max = 50, message = "物流公司名称过长") String company,
                                        @NotBlank(message = "请输入退货物流单号") @Size(max = 64, message = "退货物流单号过长") String trackingNo) {
    }

    public record ReceiveReturnRequest(String note, Boolean restoreStock) {
        public ReceiveReturnRequest(String note) {
            this(note, null);
        }
    }

    public record ShipExchangeRequest(@NotBlank(message = "请选择换货物流公司") @Size(max = 50, message = "物流公司名称过长") String company,
                                      @NotBlank(message = "请输入换货物流单号") @Size(max = 64, message = "换货物流单号过长") String trackingNo) {
    }

    public record View(Long id, Long orderId, Long orderItemId, Long memberId, String memberName, String orderNo,
                       String type, String reason,
                       List<Long> evidenceAssetIds,
                       Long desiredAmountCent, String status, String handleNote,
                       Instant handledAt, Instant slaDeadline, boolean overdue,
                       String returnCompany, String returnTrackingNo, Instant returnedAt,
                       Instant receivedAt, String exchangeCompany, String exchangeTrackingNo,
                       Instant exchangeShippedAt, Instant exchangedAt, Instant createdAt,
                       String refundStatus, Long refundAmountCent, String refundError) {
        public static View from(AfterSale item) {
            return from(item, null, null);
        }

        public static View from(AfterSale item, String memberName, String orderNo) {
            String status = displayStatus(item);
            boolean overdue = Boolean.TRUE.equals(item.getSlaBreached())
                    || item.getSlaDeadline() != null && item.getSlaDeadline().isBefore(Instant.now())
                    && !java.util.Set.of("APPROVED", "REFUNDED", "REFUND_FAILED", "REFUNDING", "REJECTED",
                            "CANCELLED", "RECEIVED", "EXCHANGED").contains(status);
            List<Long> evidence = item.getEvidenceJson() == null || item.getEvidenceJson().isBlank() ? List.of()
                    : Arrays.stream(item.getEvidenceJson().split(",")).filter(value -> !value.isBlank())
                    .map(Long::valueOf).toList();
            String refundError = item.getRefundError();
            return new View(item.getId(), item.getOrderId(), item.getOrderItemId(), item.getMemberId(),
                    memberName, orderNo, item.getType(),
                    item.getReason(), evidence,
                    item.getDesiredAmountCent(), status, item.getHandleNote(), item.getHandledAt(),
                    item.getSlaDeadline(), overdue, item.getReturnCompany(), item.getReturnTrackingNo(), item.getReturnedAt(),
                    item.getReceivedAt(), item.getExchangeCompany(), item.getExchangeTrackingNo(),
                    item.getExchangeShippedAt(), item.getExchangedAt(), item.getCreatedAt(),
                    item.getRefundStatus(), item.getRefundAmountCent(), refundError);
        }
    }

    private static String displayStatus(AfterSale item) {
        String status = item.getStatus();
        if ("APPROVED".equals(status) && item.getRefundStatus() != null
                && ("REFUND".equals(item.getType()) || "RETURN_REFUND".equals(item.getType()))) {
            if ("SUCCESS".equals(item.getRefundStatus())) return "REFUNDED";
            if ("FAILED".equals(item.getRefundStatus())) return "REFUND_FAILED";
            return "REFUNDING";
        }
        return status;
    }
}
