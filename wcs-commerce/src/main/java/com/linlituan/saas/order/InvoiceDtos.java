package com.linlituan.saas.order;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public final class InvoiceDtos {
    private InvoiceDtos() {
    }

    public record Request(Long orderId, String invoiceType,
                          @NotBlank(message = "请输入发票抬头") String title,
                          String taxNo, String email) {
    }

    public record IssueRequest(@NotBlank(message = "请输入发票号码") String invoiceNo,
                               @NotBlank(message = "请输入下载地址") String downloadUrl) {
    }

    public record View(Long id, Long orderId, String invoiceType, String title, String taxNo,
                       String email, String status, String invoiceNo, String downloadUrl,
                       Instant issuedAt, Instant createdAt) {
        public static View from(OrderInvoice invoice) {
            return new View(invoice.getId(), invoice.getOrderId(), invoice.getInvoiceType(), invoice.getTitle(),
                    invoice.getTaxNo(), invoice.getEmail(), invoice.getStatus(), invoice.getInvoiceNo(),
                    invoice.getDownloadUrl(), invoice.getIssuedAt(), invoice.getCreatedAt());
        }
    }
}
