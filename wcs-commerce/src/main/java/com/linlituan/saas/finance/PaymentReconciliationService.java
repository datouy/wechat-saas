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
        return transactions.findByTenantIdOrderByOccurredAtDesc(tenantId);
    }

    public ReconciliationSummary summary(Long tenantId, int days) {
        int safeDays = Math.min(365, Math.max(1, days));
        Instant since = LocalDate.now(ZoneId.of("Asia/Shanghai")).minusDays(safeDays - 1L)
                .atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant();
        long expectedIn = number("select coalesce(sum(pay_amount_cent),0) from saas_orders "
                + "where tenant_id = :tenantId and paid_at >= :since "
                + "and status in ('PAID','DELIVERING','COMPLETED','REFUNDED')", tenantId, since);
        long expectedOut = number("select coalesce(sum(amount_cent),0) from saas_order_refunds "
                + "where tenant_id = :tenantId and status = 'SUCCESS' and created_at >= :since",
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
    public record ReconciliationSummary(Integer days, Long expectedInflowCent, Long expectedOutflowCent,
                                        Long actualInflowCent, Long actualOutflowCent,
                                        Long expectedNetCent, Long actualNetCent, Long differenceCent,
                                        boolean balanced) { }
}
