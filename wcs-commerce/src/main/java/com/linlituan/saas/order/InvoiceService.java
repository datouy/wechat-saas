package com.linlituan.saas.order;

import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class InvoiceService {
    private final OrderInvoiceRepository invoices;
    private final OrderRepository orders;

    public InvoiceService(OrderInvoiceRepository invoices, OrderRepository orders) {
        this.invoices = invoices;
        this.orders = orders;
    }

    @Transactional
    public InvoiceDtos.View request(Long tenantId, Long memberId, InvoiceDtos.Request request) {
        if (request == null || request.orderId() == null || request.title() == null || request.title().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请选择订单并填写发票抬头");
        }
        // Serialize applications per order so the unique order_id constraint cannot turn two
        // simultaneous submissions into an internal server error.
        Order order = orders.findByIdAndTenantIdForUpdate(request.orderId(), tenantId)
                .filter(item -> item.getMemberId().equals(memberId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (!java.util.Set.of("PAID", "DELIVERING", "COMPLETED").contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "当前订单不能开票");
        }
        OrderInvoice invoice = invoices.findByTenantIdAndOrderId(tenantId, order.getId()).orElseGet(OrderInvoice::new);
        if ("ISSUED".equals(invoice.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_ISSUED", "订单已开票");
        }
        invoice.setTenantId(tenantId);
        invoice.setOrderId(order.getId());
        invoice.setMemberId(memberId);
        String invoiceType = request.invoiceType() == null || request.invoiceType().isBlank()
                ? "PERSONAL" : request.invoiceType().trim().toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("PERSONAL", "COMPANY").contains(invoiceType)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVOICE_TYPE", "发票类型无效");
        }
        invoice.setInvoiceType(invoiceType);
        invoice.setTitle(request.title().trim());
        invoice.setTaxNo(trim(request.taxNo(), 64));
        invoice.setEmail(trim(request.email(), 120));
        invoice.setStatus("REQUESTED");
        return InvoiceDtos.View.from(invoices.save(invoice));
    }

    public List<InvoiceDtos.View> mine(Long tenantId, Long memberId) {
        return invoices.findByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId).stream()
                .map(InvoiceDtos.View::from).toList();
    }

    public List<InvoiceDtos.View> list(Long tenantId) {
        return list(tenantId, 0, 100);
    }

    public List<InvoiceDtos.View> list(Long tenantId, int page, int size) {
        return list(tenantId, null, page, size);
    }

    public List<InvoiceDtos.View> list(Long tenantId, Long storeId, int page, int size) {
        return invoices.findForScope(tenantId, storeId,
                        org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size))))
                .getContent().stream().map(InvoiceDtos.View::from).toList();
    }

    public void assertStoreScope(Long tenantId, Long invoiceId, Long storeId) {
        if (storeId == null) return;
        OrderInvoice invoice = invoices.findByIdAndTenantId(invoiceId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "发票申请不存在"));
        Order order = orders.findByIdAndTenantId(invoice.getOrderId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (!storeId.equals(order.getStoreId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "STORE_SCOPE", "无权处理其他门店发票");
        }
    }

    @Transactional
    public InvoiceDtos.View issue(Long tenantId, Long id, InvoiceDtos.IssueRequest request) {
        if (request == null || request.invoiceNo() == null || request.invoiceNo().isBlank()
                || request.downloadUrl() == null || request.downloadUrl().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请填写发票号码和下载地址");
        }
        OrderInvoice invoice = invoices.findByIdAndTenantIdForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "发票申请不存在"));
        if (!"REQUESTED".equals(invoice.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_STATE", "当前发票申请不能重复开具");
        }
        invoice.setStatus("ISSUED");
        invoice.setInvoiceNo(request.invoiceNo().trim());
        invoice.setDownloadUrl(request.downloadUrl().trim());
        invoice.setIssuedAt(Instant.now());
        return InvoiceDtos.View.from(invoices.save(invoice));
    }

    private String trim(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }
}
