package com.linlituan.saas.order;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class InvoiceDtos {
    private InvoiceDtos() {
    }

    public record Request(@NotNull(message = "请选择需要开票的订单") Long orderId,
                          @Size(max = 24, message = "发票类型过长") String invoiceType,
                          @NotBlank(message = "请输入发票抬头") @Size(max = 120, message = "发票抬头不能超过 120 个字符") String title,
                          @Size(max = 64, message = "税号不能超过 64 个字符") String taxNo,
                          @Size(max = 120, message = "邮箱不能超过 120 个字符") String email) {
    }

    public record IssueRequest(@NotBlank(message = "请输入发票号码") @Size(max = 64, message = "发票号码不能超过 64 个字符") String invoiceNo,
                               @NotBlank(message = "请输入下载地址") @Size(max = 500, message = "下载地址不能超过 500 个字符") String downloadUrl) {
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
