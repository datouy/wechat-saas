package com.linlituan.saas.analytics;

import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.product.ProductBehaviorEventRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
public class BusinessAnalyticsService {
    private final ProductBehaviorEventRepository events;
    private final OrderRepository orders;
    private final EntityManager entityManager;

    public BusinessAnalyticsService(ProductBehaviorEventRepository events,
                                    OrderRepository orders, EntityManager entityManager) {
        this.events = events;
        this.orders = orders;
        this.entityManager = entityManager;
    }

    public AnalyticsReport report(Long tenantId, int days) {
        int safeDays = Math.min(365, Math.max(1, days));
        Instant since = Instant.now().minus(safeDays, ChronoUnit.DAYS);
        long views = events.countByTenantIdAndEventTypeAndCreatedAtAfter(tenantId, "VIEW", since);
        long cartAdds = events.countByTenantIdAndEventTypeAndCreatedAtAfter(tenantId, "CART_ADD", since);
        long created = orders.countByTenantIdAndCreatedAtAfter(tenantId, since);
        long paid = orders.countByTenantIdAndPaidAtAfter(tenantId, since);
        long repurchases = events.countByTenantIdAndEventTypeAndCreatedAtAfter(tenantId, "REPURCHASE", since);
        double viewToCart = rate(cartAdds, views);
        double cartToOrder = rate(created, cartAdds);
        double orderToPaid = rate(paid, created);
        double viewToPaid = rate(paid, views);
        List<FunnelStage> funnel = List.of(
                new FunnelStage("浏览", views),
                new FunnelStage("加购", cartAdds),
                new FunnelStage("下单", created),
                new FunnelStage("支付", paid));

        long buyers = number("select count(distinct member_id) from saas_orders "
                + "where tenant_id = :tenantId and paid_at >= :since and status <> 'REFUNDED'", tenantId, since);
        long repeatBuyers = number("select count(*) from (select member_id from saas_orders "
                + "where tenant_id = :tenantId and paid_at >= :since and status <> 'REFUNDED' "
                + "group by member_id having count(*) > 1) x", tenantId, since);
        double repurchaseRate = rate(repeatBuyers, buyers);

        long revenue = number("select coalesce(sum(pay_amount_cent - refunded_amount_cent),0) from saas_orders "
                + "where tenant_id = :tenantId and paid_at >= :since "
                + "and status in ('PAID','DELIVERING','COMPLETED')", tenantId, since);

        @SuppressWarnings("unchecked")
        List<Object[]> roiRows = entityManager.createNativeQuery(
                "select a.id, a.title, a.activity_type, a.cost_cent, "
                        + "coalesce(sum(case when o.status in ('PAID','DELIVERING','COMPLETED') then o.pay_amount_cent else 0 end),0) revenue "
                        + "from saas_marketing_activities a left join saas_orders o "
                        + "on o.tenant_id = a.tenant_id and o.marketing_activity_id = a.id "
                        + "and o.created_at >= :since "
                        + "where a.tenant_id = :tenantId and a.created_at >= :since "
                        + "group by a.id, a.title, a.activity_type, a.cost_cent order by revenue desc")
                .setParameter("tenantId", tenantId).setParameter("since", since).getResultList();
        List<CampaignRoi> roi = new ArrayList<>();
        for (Object[] row : roiRows) {
            long cost = ((Number) row[3]).longValue();
            long activityRevenue = ((Number) row[4]).longValue();
            double ratio = cost <= 0 ? 0 : BigDecimal.valueOf(activityRevenue - cost)
                    .divide(BigDecimal.valueOf(cost), 4, RoundingMode.HALF_UP).doubleValue();
            roi.add(new CampaignRoi(((Number) row[0]).longValue(), row[1].toString(), row[2].toString(),
                    cost, activityRevenue, ratio));
        }
        @SuppressWarnings("unchecked")
        List<Object[]> reductionRows = entityManager.createNativeQuery(
                "select r.id, r.title, "
                        + "coalesce(sum(case when o.status in ('PAID','DELIVERING','COMPLETED') "
                        + "then o.marketing_discount_cent else 0 end),0) discount_cost, "
                        + "coalesce(sum(case when o.status in ('PAID','DELIVERING','COMPLETED') "
                        + "then o.pay_amount_cent else 0 end),0) revenue "
                        + "from saas_full_reduction_rules r left join saas_orders o "
                        + "on o.tenant_id = r.tenant_id and o.marketing_activity_id = r.id "
                        + "and o.marketing_type = 'FULL_REDUCTION' and o.created_at >= :since "
                        + "where r.tenant_id = :tenantId and r.created_at >= :since "
                        + "group by r.id, r.title order by revenue desc")
                .setParameter("tenantId", tenantId).setParameter("since", since).getResultList();
        for (Object[] row : reductionRows) {
            long cost = ((Number) row[2]).longValue();
            long activityRevenue = ((Number) row[3]).longValue();
            double ratio = cost <= 0 ? 0 : BigDecimal.valueOf(activityRevenue - cost)
                    .divide(BigDecimal.valueOf(cost), 4, RoundingMode.HALF_UP).doubleValue();
            roi.add(new CampaignRoi(((Number) row[0]).longValue(), row[1].toString(), "FULL_REDUCTION",
                    cost, activityRevenue, ratio));
        }
        return new AnalyticsReport(safeDays, since, views, cartAdds, created, paid, repurchases,
                buyers, repeatBuyers, repurchaseRate, revenue, viewToCart, cartToOrder,
                orderToPaid, viewToPaid, funnel, roi);
    }

    private long number(String sql, Long tenantId, Instant since) {
        return ((Number) entityManager.createNativeQuery(sql).setParameter("tenantId", tenantId)
                .setParameter("since", since).getSingleResult()).longValue();
    }

    private double rate(long numerator, long denominator) {
        return denominator <= 0 ? 0 : BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), 4, RoundingMode.HALF_UP).doubleValue();
    }

    public record FunnelStage(String name, Long count) { }
    public record CampaignRoi(Long activityId, String title, String type, Long costCent,
                              Long revenueCent, Double roi) { }
    public record AnalyticsReport(Integer days, Instant since, Long views, Long cartAdds,
                                  Long orderCount, Long paidCount, Long repurchaseEvents,
                                  Long buyers, Long repeatBuyers, Double repurchaseRate,
                                  Long revenueCent, Double viewToCartRate, Double cartToOrderRate,
                                  Double orderToPaidRate, Double viewToPaidRate,
                                  List<FunnelStage> funnel, List<CampaignRoi> campaignRoi) { }
}
