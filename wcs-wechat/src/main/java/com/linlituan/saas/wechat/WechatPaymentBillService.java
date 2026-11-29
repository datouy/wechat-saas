package com.linlituan.saas.wechat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
public class WechatPaymentBillService {
    private final WechatPaymentApi paymentApi;
    private final TenantWechatConfigService configs;
    private final PaymentBillLineRepository bills;
    private final OrderRepository orders;
    private final ObjectMapper objectMapper;

    public WechatPaymentBillService(WechatPaymentApi paymentApi, TenantWechatConfigService configs,
                                    PaymentBillLineRepository bills, OrderRepository orders,
                                    ObjectMapper objectMapper) {
        this.paymentApi = paymentApi;
        this.configs = configs;
        this.bills = bills;
        this.orders = orders;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BillSummary importBill(Long tenantId, LocalDate date) {
        bills.deleteByTenantIdAndBillDate(tenantId, date);
        List<PaymentBillLine> lines;
        if (configs.runtime(tenantId).mock()) {
            lines = mockBill(tenantId, date);
        } else {
            lines = parse(tenantId, date, paymentApi.downloadTradeBill(tenantId, date));
        }
        bills.saveAll(lines);
        return summary(tenantId, date);
    }

    public BillSummary summary(Long tenantId, LocalDate date) {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        Instant from = date.atStartOfDay(zone).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(zone).toInstant();
        List<Order> local = orders.findByTenantIdAndPaidAtBetween(tenantId, from, to);
        Map<String, PaymentBillLine> remote = new LinkedHashMap<>();
        for (PaymentBillLine line : bills.findByTenantIdAndBillDateOrderByOrderNoAsc(tenantId, date)) {
            remote.put(line.getOrderNo(), line);
        }
        List<Mismatch> mismatches = new ArrayList<>();
        long matchedAmount = 0;
        Set<String> localOrderNos = new HashSet<>();
        for (Order order : local) {
            localOrderNos.add(order.getOrderNo());
            PaymentBillLine line = remote.get(order.getOrderNo());
            if (line == null) {
                mismatches.add(new Mismatch("MISSING_IN_BILL", order.getOrderNo(), order.getPayAmountCent(), 0L, "官方账单缺少该订单"));
            } else if (!line.getAmountCent().equals(order.getPayAmountCent())) {
                mismatches.add(new Mismatch("AMOUNT_MISMATCH", order.getOrderNo(), order.getPayAmountCent(),
                        line.getAmountCent(), "订单实付与官方账单金额不一致"));
            } else {
                matchedAmount += line.getAmountCent();
            }
        }
        for (PaymentBillLine line : remote.values()) {
            if (!localOrderNos.contains(line.getOrderNo())) {
                mismatches.add(new Mismatch("MISSING_LOCAL", line.getOrderNo(), 0L, line.getAmountCent(), "官方账单存在本地缺失订单"));
            }
        }
        long billAmount = remote.values().stream().mapToLong(PaymentBillLine::getAmountCent).sum();
        long localAmount = local.stream().mapToLong(Order::getPayAmountCent).sum();
        return new BillSummary(date.toString(), local.size(), remote.size(), matchedAmount, localAmount,
                billAmount, billAmount - localAmount, mismatches.isEmpty(), mismatches);
    }

    private List<PaymentBillLine> mockBill(Long tenantId, LocalDate date) {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        return orders.findByTenantIdAndPaidAtBetween(tenantId,
                        date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant()).stream()
                .map(order -> line(tenantId, date, "MOCK-" + order.getOrderNo(), order.getOrderNo(),
                        "SUCCESS", order.getPayAmountCent(), 0L, order.getPaymentMode()))
                .toList();
    }

    private List<PaymentBillLine> parse(Long tenantId, LocalDate date, String csv) {
        String[] rows = csv.replace("\uFEFF", "").split("\r?\n");
        if (rows.length < 2) return List.of();
        List<String> headers = splitCsv(rows[0]);
        Map<String, Integer> header = new HashMap<>();
        for (int i = 0; i < headers.size(); i++) header.put(headers.get(i).trim(), i);
        List<PaymentBillLine> result = new ArrayList<>();
        for (int r = 1; r < rows.length; r++) {
            if (rows[r].isBlank()) continue;
            List<String> values = splitCsv(rows[r]);
            String orderNo = value(values, header, "商户订单号");
            if (orderNo.isBlank()) continue;
            result.add(line(tenantId, date, value(values, header, "微信订单号"), orderNo,
                    value(values, header, "交易状态"), yuan(value(values, header, "订单金额")),
                    yuan(value(values, header, "退款金额")), value(values, header, "交易类型")));
        }
        return result;
    }

    private PaymentBillLine line(Long tenantId, LocalDate date, String transactionId, String orderNo,
                                 String state, long amount, long refund, String channel) {
        PaymentBillLine line = new PaymentBillLine();
        line.setTenantId(tenantId);
        line.setBillDate(date);
        line.setTransactionId(transactionId);
        line.setOrderNo(orderNo);
        line.setTradeState(state);
        line.setAmountCent(amount);
        line.setRefundCent(refund);
        line.setChannel(channel);
        try { line.setRawJson(objectMapper.writeValueAsString(Map.of("orderNo", orderNo, "state", state,
                "amountCent", amount, "refundCent", refund))); }
        catch (Exception ex) { line.setRawJson("{}"); }
        return line;
    }

    private List<String> splitCsv(String row) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < row.length(); i++) {
            char ch = row.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < row.length() && row.charAt(i + 1) == '"') { current.append('"'); i++; }
                else quoted = !quoted;
            } else if (ch == ',' && !quoted) { values.add(current.toString()); current.setLength(0); }
            else current.append(ch);
        }
        values.add(current.toString());
        return values;
    }

    private String value(List<String> values, Map<String, Integer> header, String key) {
        Integer index = header.get(key);
        return index == null || index >= values.size() ? "" : values.get(index).trim();
    }

    private long yuan(String value) {
        try { return new BigDecimal(value).movePointRight(2).longValue(); }
        catch (Exception ex) { return 0L; }
    }

    public record Mismatch(String type, String orderNo, Long localAmountCent, Long billAmountCent, String message) { }
    public record BillSummary(String date, Integer localCount, Integer billCount, Long matchedAmountCent,
                              Long localAmountCent, Long billAmountCent, Long differenceCent,
                              boolean balanced, List<Mismatch> mismatches) { }
}
