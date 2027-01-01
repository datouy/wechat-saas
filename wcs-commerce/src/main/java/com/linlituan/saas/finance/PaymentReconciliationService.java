package com.linlituan.saas.finance;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class PaymentReconciliationService {
    private final GatewayTransactionRepository transactions;
    private final EntityManager entityManager;

    public PaymentReconciliationService(GatewayTransactionRepository transactions, EntityManager entityManager) {
        this.transactions = transactions;
        this.entityManager = entityManager;
    }

    public List<DailyReconciliation> daily(Long tenantId, int days) {
        LocalDate since = LocalDate.now(ZoneId.of("Asia/Shanghai")).minusDays(Math.max(1, days) - 1L);
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(
                "select cast(occurred_at as date) as tx_date, channel, "
                        + "sum(case when direction = 'IN' then amount_cent else 0 end) as inflow, "
                        + "sum(case when direction = 'OUT' then amount_cent else 0 end) as outflow "
                        + "from saas_gateway_transactions where tenant_id = :tenantId "
                        + "and occurred_at >= :since and status = 'SUCCESS' "
                        + "group by cast(occurred_at as date), channel order by tx_date desc")
                .setParameter("tenantId", tenantId)
                .setParameter("since", since.atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant())
                .getResultList();
        return rows.stream().map(row -> new DailyReconciliation(row[0].toString(), row[1].toString(),
                ((Number) row[2]).longValue(), ((Number) row[3]).longValue(),
                ((Number) row[2]).longValue() - ((Number) row[3]).longValue())).toList();
    }

    public List<GatewayTransaction> raw(Long tenantId) {
        return raw(tenantId, 0, 100);
    }

    public List<GatewayTransaction> raw(Long tenantId, int page, int size) {
        return transactions.findByTenantIdOrderByOccurredAtDesc(tenantId,
                org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size))))
                .getContent();
    }

    public ReconciliationSummary summary(Long tenantId, int days) {
        int safeDays = Math.min(365, Math.max(1, days));
        Instant since = LocalDate.now(ZoneId.of("Asia/Shanghai")).minusDays(safeDays - 1L)
                .atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant();
        long expectedIn = number("select coalesce(sum(pay_amount_cent),0) from saas_orders "
                + "where tenant_id = :tenantId and paid_at >= :since "
                + "and (status in ('PAID','DELIVERING','COMPLETED','REFUNDED') "
                + "or (status = 'CANCELLED' and late_payment_at is not null))", tenantId, since);
        long expectedOut = number("select coalesce(sum(amount_cent),0) from saas_order_refunds "
                + "where tenant_id = :tenantId and status = 'SUCCESS' "
                + "and coalesce(completed_at, created_at) >= :since",
                tenantId, since);
        long actualIn = number("select coalesce(sum(amount_cent),0) from saas_gateway_transactions "
                + "where tenant_id = :tenantId and status = 'SUCCESS' and direction = 'IN' "
                + "and occurred_at >= :since", tenantId, since);
        long actualOut = number("select coalesce(sum(amount_cent),0) from saas_gateway_transactions "
                + "where tenant_id = :tenantId and status = 'SUCCESS' and direction = 'OUT' "
                + "and occurred_at >= :since", tenantId, since);
        long expectedNet = expectedIn - expectedOut;
        long actualNet = actualIn - actualOut;
        return new ReconciliationSummary(safeDays, expectedIn, expectedOut, actualIn, actualOut,
                expectedNet, actualNet, expectedNet - actualNet,
                expectedIn == actualIn && expectedOut == actualOut);
    }

    private long number(String sql, Long tenantId, Instant since) {
        return ((Number) entityManager.createNativeQuery(sql).setParameter("tenantId", tenantId)
                .setParameter("since", since).getSingleResult()).longValue();
    }

    public record DailyReconciliation(String date, String channel, Long inflowCent,
                                      Long outflowCent, Long netCent) { }

    /** Lists the specific orders behind a reconciliation gap so finance never has to eyeball CSVs. */
    public List<DiscrepancyOrder> discrepancies(Long tenantId, int days) {
        int safeDays = Math.min(365, Math.max(1, days));
        Instant since = LocalDate.now(ZoneId.of("Asia/Shanghai")).minusDays(safeDays - 1L)
                .atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant();
        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(
                "select o.id, o.order_no, o.status, o.pay_amount_cent, o.refunded_amount_cent, o.payment_mode, "
                        + "coalesce(sum(case when t.direction = 'IN' and t.status = 'SUCCESS' then t.amount_cent else 0 end), 0) as in_amt, "
                        + "coalesce(sum(case when t.direction = 'OUT' and t.status = 'SUCCESS' then t.amount_cent else 0 end), 0) as out_amt "
                        + "from saas_orders o left join saas_gateway_transactions t on t.order_id = o.id and t.tenant_id = o.tenant_id "
                        + "where o.tenant_id = :tenantId and o.created_at >= :since "
                        + "group by o.id, o.order_no, o.status, o.pay_amount_cent, o.refunded_amount_cent, o.payment_mode")
                .setParameter("tenantId", tenantId)
                .setParameter("since", since)
                .getResultList();
        List<DiscrepancyOrder> result = new java.util.ArrayList<>();
        for (Object[] r : rows) {
            String status = r[2].toString();
            long pay = ((Number) r[3]).longValue();
            long refunded = r[4] == null ? 0L : ((Number) r[4]).longValue();
            long inAmt = ((Number) r[6]).longValue();
            long outAmt = ((Number) r[7]).longValue();
            boolean hasPaidMoney = java.util.Set.of("PAID", "DELIVERING", "COMPLETED", "REFUNDED").contains(status)
                    || refunded > 0 || outAmt > 0 || inAmt > 0;
            if (hasPaidMoney && inAmt != pay) {
                result.add(new DiscrepancyOrder(((Number) r[0]).longValue(), r[1].toString(), status, pay, inAmt,
                        outAmt, refunded, "订单已发生收款但入账流水不一致（可能漏记或重复记账）"));
            } else if (refunded != outAmt) {
                result.add(new DiscrepancyOrder(((Number) r[0]).longValue(), r[1].toString(), status, pay, inAmt,
                        outAmt, refunded, "订单已退金额与退款出账流水不一致"));
            }
        }
        return result.stream().limit(200).toList();
    }

    public record DiscrepancyOrder(Long orderId, String orderNo, String status, Long payAmountCent,
                                   Long ledgerInflowCent, Long ledgerOutflowCent, Long refundedAmountCent,
                                   String reason) { }
    public record ReconciliationSummary(Integer days, Long expectedInflowCent, Long expectedOutflowCent,
                                        Long actualInflowCent, Long actualOutflowCent,
                                        Long expectedNetCent, Long actualNetCent, Long differenceCent,
                                        boolean balanced) { }
}
