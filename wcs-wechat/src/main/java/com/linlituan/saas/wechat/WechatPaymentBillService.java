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
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private final WechatPaymentApi paymentApi;
    private final TenantWechatConfigService configs;
    private final PaymentBillLineRepository bills;
    private final OrderRepository orders;
    private final jakarta.persistence.EntityManager entityManager;
    private final ObjectMapper objectMapper;

    public WechatPaymentBillService(WechatPaymentApi paymentApi, TenantWechatConfigService configs,
                                    PaymentBillLineRepository bills, OrderRepository orders,
                                    jakarta.persistence.EntityManager entityManager, ObjectMapper objectMapper) {
        this.paymentApi = paymentApi;
        this.configs = configs;
        this.bills = bills;
        this.orders = orders;
        this.entityManager = entityManager;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public BillSummary importBill(Long tenantId, LocalDate date) {
        return importBill(tenantId, date, null);
    }

    @Transactional
    public BillSummary importBill(Long tenantId, LocalDate date, String uploadedCsv) {
        bills.deleteByTenantIdAndBillDate(tenantId, date);
        bills.flush();
        List<PaymentBillLine> lines;
        if (uploadedCsv != null && !uploadedCsv.isBlank()) {
            lines = parse(tenantId, date, uploadedCsv);
        } else if (configs.runtime(tenantId).mock()) {
            lines = mockBill(tenantId, date);
        } else {
            lines = parse(tenantId, date, paymentApi.downloadTradeBill(tenantId, date));
        }
        bills.saveAll(lines);
        return summary(tenantId, date);
    }

    public BillSummary summary(Long tenantId, LocalDate date) {
        Instant from = date.atStartOfDay(SHANGHAI).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(SHANGHAI).toInstant();

        Set<Long> paidTodayIds = new HashSet<>();
        Map<Long, Long> localRefundToday = new HashMap<>();
        for (Order order : orders.findByTenantIdAndPaidAtBetween(tenantId, from, to)) {
            if (order.getPayAmountCent() != null) paidTodayIds.add(order.getId());
        }
        @SuppressWarnings("unchecked")
        List<Object[]> refundRows = entityManager.createNativeQuery(
                "select order_id, coalesce(sum(amount_cent), 0) from saas_order_refunds "
                        + "where tenant_id = :tenantId and status = 'SUCCESS' "
                        + "and coalesce(completed_at, created_at) >= :from and coalesce(completed_at, created_at) < :to "
                        + "group by order_id")
                .setParameter("tenantId", tenantId)
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList();
        for (Object[] row : refundRows) {
            localRefundToday.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        Set<Long> activeIds = new HashSet<>(paidTodayIds);
        activeIds.addAll(localRefundToday.keySet());
        Map<Long, Order> localById = activeIds.isEmpty() ? Map.of()
                : orders.findByIdInAndTenantId(activeIds, tenantId).stream()
                        .collect(LinkedHashMap::new, (m, o) -> m.put(o.getId(), o), Map::putAll);

        Map<String, long[]> billTotals = new LinkedHashMap<>();
        Map<String, String> billStates = new HashMap<>();
        for (PaymentBillLine line : bills.findByTenantIdAndBillDateOrderByOrderNoAsc(tenantId, date)) {
            if (line.getOrderNo() == null || line.getOrderNo().isBlank()) continue;
            long[] agg = billTotals.computeIfAbsent(line.getOrderNo(), k -> new long[]{0L, 0L});
            long lineAmount = line.getAmountCent() == null ? 0L : line.getAmountCent();
            if (lineAmount > agg[0]) agg[0] = lineAmount;
            agg[1] += line.getRefundCent() == null ? 0L : line.getRefundCent();
            billStates.put(line.getOrderNo(), line.getTradeState());
        }

        List<Mismatch> mismatches = new ArrayList<>();
        long matchedAmount = 0L;
        long localAmount = 0L;
        long localRefundTotal = 0L;
        long billRefundTotal = 0L;
        Map<String, Order> localByOrderNo = new LinkedHashMap<>();
        for (Order order : localById.values()) {
            localByOrderNo.put(order.getOrderNo(), order);
        }

        Set<String> allOrderNos = new TreeSet<>();
        allOrderNos.addAll(localByOrderNo.keySet());
        allOrderNos.addAll(billTotals.keySet());

        for (String orderNo : allOrderNos) {
            Order local = localByOrderNo.get(orderNo);
            long[] bill = billTotals.get(orderNo);
            long billOrderAmount = bill == null ? 0L : bill[0];
            long billRefund = bill == null ? 0L : bill[1];
            billRefundTotal += billRefund;

            if (local == null) {
                mismatches.add(new Mismatch("MISSING_LOCAL", orderNo, 0L, billOrderAmount,
                        "官方账单有这笔交易/退款，但本地未查到"));
                continue;
            }
            long payAmount = local.getPayAmountCent() == null ? 0L : local.getPayAmountCent();
            boolean paidToday = paidTodayIds.contains(local.getId());
            if (paidToday) localAmount += payAmount;
            boolean inBill = bill != null;
            if (paidToday && !inBill) {
                mismatches.add(new Mismatch("MISSING_IN_BILL", orderNo, payAmount, 0L,
                        "本地已收款，但官方账单缺少该订单"));
            }
            if (paidToday && inBill && billOrderAmount != payAmount) {
                mismatches.add(new Mismatch("AMOUNT_MISMATCH", orderNo, payAmount, billOrderAmount,
                        "订单实付与官方账单金额不一致"));
            }
            long localRefund = localRefundToday.getOrDefault(local.getId(), 0L);
            localRefundTotal += localRefund;
            if (localRefund != billRefund) {
                mismatches.add(new Mismatch("REFUND_MISMATCH", orderNo, localRefund, billRefund,
                        "当日退款金额不一致：本地退款成功 ¥" + String.format("%.2f", localRefund / 100.0)
                                + "，官方账单退款 ¥" + String.format("%.2f", billRefund / 100.0)));
            }
            if (inBill && local.getStatus() != null && "CANCELLED".equals(local.getStatus())
                    && !"REFUND".equals(billStates.get(orderNo)) && billRefund == 0L) {
                mismatches.add(new Mismatch("CANCELLED_BUT_PAID", orderNo, payAmount, billOrderAmount,
                        "本地订单已取消，但官方账单显示已收款且未退款，请立即核查是否漏退款"));
            }
            if (inBill && paidToday && billOrderAmount == payAmount && localRefund == billRefund) {
                matchedAmount += payAmount;
            }
        }

        long billAmount = billTotals.values().stream().mapToLong(arr -> arr[0]).sum();
        return new BillSummary(date.toString(), localByOrderNo.size(), billTotals.size(), matchedAmount,
                localAmount, billAmount, (billAmount - localAmount) + (billRefundTotal - localRefundTotal),
                mismatches.isEmpty(), mismatches, localRefundTotal, billRefundTotal);
    }

    private List<PaymentBillLine> mockBill(Long tenantId, LocalDate date) {
        return orders.findByTenantIdAndPaidAtBetween(tenantId,
                        date.atStartOfDay(SHANGHAI).toInstant(), date.plusDays(1).atStartOfDay(SHANGHAI).toInstant()).stream()
                .map(order -> line(tenantId, date, "MOCK-" + order.getOrderNo(), order.getOrderNo(),
                        "SUCCESS", order.getPayAmountCent(), 0L, order.getPaymentMode()))
                .toList();
    }

    List<PaymentBillLine> parse(Long tenantId, LocalDate date, String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        String normalized = csv.replace("\uFEFF", "");
        List<List<String>> records = parseCsvRecords(normalized);
        if (records.isEmpty()) return List.of();
        int headerIndex = -1;
        Map<String, Integer> header = new HashMap<>();
        for (int i = 0; i < records.size(); i++) {
            List<String> row = records.get(i);
            Set<String> cleaned = new HashSet<>();
            for (String cell : row) cleaned.add(cleanCell(cell));
            if (cleaned.contains("商户订单号") && (cleaned.contains("交易状态") || cleaned.contains("订单金额"))) {
                headerIndex = i;
                for (int c = 0; c < row.size(); c++) header.put(cleanCell(row.get(c)), c);
                break;
            }
        }
        if (headerIndex < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WECHAT_BILL_FORMAT",
                    "未识别到微信支付官方账单表头（需要包含“商户订单号”“订单金额”），请确认下载的是交易账单 CSV");
        }
        List<PaymentBillLine> result = new ArrayList<>();
        for (int r = headerIndex + 1; r < records.size(); r++) {
            List<String> row = records.get(r);
            if (row.isEmpty()) continue;
            String firstClean = cleanCell(row.get(0));
            String orderNo = value(row, header, "商户订单号");
            if (firstClean.isBlank() || firstClean.startsWith("总") || orderNo.isBlank() || orderNo.startsWith("总")) continue;
            long amount = firstPresentYuan(row, header, "订单金额", "应结订单金额");
            long refund = firstPresentYuan(row, header, "退款金额", "申请退款金额");
            result.add(line(tenantId, date, value(row, header, "微信订单号"), orderNo,
                    value(row, header, "交易状态"), amount, refund, value(row, header, "交易类型")));
        }
        return result;
    }

    static List<List<String>> parseCsvRecords(String csv) {
        List<List<String>> records = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < csv.length(); i++) {
            char ch = csv.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else quoted = false;
                } else field.append(ch);
            } else {
                if (ch == '"' && field.length() == 0) quoted = true;
                else if (ch == ',') { row.add(field.toString()); field.setLength(0); }
                else if (ch == '\n') { row.add(field.toString()); field.setLength(0); records.add(row); row = new ArrayList<>(); }
                else if (ch != '\r') field.append(ch);
            }
        }
        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            records.add(row);
        }
        return records;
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
        try {
            line.setRawJson(objectMapper.writeValueAsString(Map.of(
                    "orderNo", orderNo, "state", state, "amountCent", amount, "refundCent", refund)));
        } catch (Exception ex) {
            line.setRawJson("{}");
        }
        return line;
    }

    private String cleanCell(String value) {
        if (value == null) return "";
        String s = value.trim();
        if (s.startsWith("`")) s = s.substring(1).trim();
        return s;
    }

    private String value(List<String> values, Map<String, Integer> header, String key) {
        Integer index = header.get(key);
        return index == null || index >= values.size() ? "" : cleanCell(values.get(index));
    }

    private long firstPresentYuan(List<String> row, Map<String, Integer> header, String... keys) {
        for (String key : keys) {
            String raw = value(row, header, key);
            if (!raw.isBlank()) return yuan(raw);
        }
        return 0L;
    }

    private long yuan(String value) {
        try {
            if (value == null || value.isBlank()) return 0L;
            return new BigDecimal(value.replace(",", "").trim()).movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
        } catch (Exception ex) {
            return 0L;
        }
    }

    public record Mismatch(String type, String orderNo, Long localAmountCent, Long billAmountCent, String message) { }

    public record BillSummary(String date, Integer localCount, Integer billCount, Long matchedAmountCent,
                              Long localAmountCent, Long billAmountCent, Long differenceCent,
                              boolean balanced, List<Mismatch> mismatches,
                              Long localRefundCent, Long billRefundCent) {
        public BillSummary(String date, Integer localCount, Integer billCount, Long matchedAmountCent,
                           Long localAmountCent, Long billAmountCent, Long differenceCent,
                           boolean balanced, List<Mismatch> mismatches) {
            this(date, localCount, billCount, matchedAmountCent, localAmountCent, billAmountCent,
                    differenceCent, balanced, mismatches, 0L, 0L);
        }
    }
}
