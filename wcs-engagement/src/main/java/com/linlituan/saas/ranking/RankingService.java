package com.linlituan.saas.ranking;

import com.linlituan.saas.common.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class RankingService {
    private static final Map<String, String> DEFAULT_TITLES = Map.of(
            "PRODUCT", "热销商品榜", "LEADER", "团长佣金榜",
            "MEMBER", "会员消费榜", "COMMUNITY", "社区成交榜");
    private static final Set<String> TYPES = DEFAULT_TITLES.keySet();
    private final RankingConfigRepository configs;
    private final EntityManager entityManager;

    public RankingService(RankingConfigRepository configs, EntityManager entityManager) {
        this.configs = configs;
        this.entityManager = entityManager;
    }

    @Transactional
    public List<RankingDtos.ConfigView> configs(Long tenantId) {
        ensureDefaults(tenantId);
        return configs.findByTenantIdOrderByRankingTypeAsc(tenantId).stream()
                .map(RankingDtos.ConfigView::from).toList();
    }

    @Transactional
    public RankingDtos.ConfigView update(Long tenantId, String type, RankingDtos.ConfigUpdate request) {
        String normalized = normalizeType(type);
        ensureDefaults(tenantId);
        RankingConfig config = configs.findByTenantIdAndRankingType(tenantId, normalized).orElseThrow();
        config.setTitle(request.title().trim());
        if (request.periodDays() != null) config.setPeriodDays(Math.min(3650, Math.max(1, request.periodDays())));
        if (request.limitSize() != null) config.setLimitSize(Math.min(100, Math.max(1, request.limitSize())));
        if (request.enabled() != null) config.setEnabled(request.enabled());
        configs.save(config);
        return RankingDtos.ConfigView.from(config);
    }

    @Transactional
    public RankingDtos.Board board(Long tenantId, String type, Integer daysOverride) {
        String normalized = normalizeType(type);
        ensureDefaults(tenantId);
        RankingConfig config = configs.findByTenantIdAndRankingType(tenantId, normalized).orElseThrow();
        if (!Boolean.TRUE.equals(config.getEnabled())) {
            throw new ApiException(HttpStatus.CONFLICT, "RANKING_DISABLED", "该榜单暂未开放");
        }
        int days = daysOverride == null ? config.getPeriodDays() : Math.min(3650, Math.max(1, daysOverride));
        int limit = Math.min(100, Math.max(1, config.getLimitSize()));
        Instant since = Instant.now().minus(days, ChronoUnit.DAYS);
        Query query = entityManager.createNativeQuery(sql(normalized));
        query.setParameter("tenantId", tenantId);
        query.setParameter("since", since);
        query.setMaxResults(limit);
        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<RankingDtos.Entry> entries = new ArrayList<>();
        int rank = 1;
        for (Object[] row : rows) {
            entries.add(new RankingDtos.Entry(rank++, number(row[0]), text(row[1]), number(row[2]),
                    number(row[3]), secondaryUnit(normalized)));
        }
        return new RankingDtos.Board(normalized, config.getTitle(), days, limit, Instant.now(), entries);
    }

    private void ensureDefaults(Long tenantId) {
        for (Map.Entry<String, String> item : DEFAULT_TITLES.entrySet()) {
            if (configs.findByTenantIdAndRankingType(tenantId, item.getKey()).isPresent()) continue;
            RankingConfig config = new RankingConfig();
            config.setTenantId(tenantId);
            config.setRankingType(item.getKey());
            config.setTitle(item.getValue());
            config.setPeriodDays(item.getKey().equals("PRODUCT") ? 7 : 30);
            config.setLimitSize(10);
            config.setEnabled(true);
            configs.save(config);
        }
    }

    private String sql(String type) {
        return switch (type) {
            case "PRODUCT" -> "select p.id, p.name, sum(oi.subtotal_cent) as rank_value, sum(oi.quantity) as secondary_value "
                    + "from saas_order_items oi join saas_orders o on oi.order_id = o.id "
                    + "join saas_products p on p.id = oi.product_id "
                    + "where o.tenant_id = :tenantId and o.paid_at is not null and o.status <> 'REFUNDED' "
                    + "and o.paid_at >= :since group by p.id, p.name order by rank_value desc";
            case "MEMBER" -> "select m.id, m.nickname, sum(o.pay_amount_cent - coalesce(o.refunded_amount_cent,0)) as rank_value, "
                    + "count(o.id) as secondary_value from saas_orders o join saas_members m on m.id = o.member_id "
                    + "where o.tenant_id = :tenantId and o.paid_at is not null and o.paid_at >= :since "
                    + "and o.status <> 'REFUNDED' group by m.id, m.nickname order by rank_value desc";
            case "LEADER" -> "select l.id, m.nickname, sum(c.amount_cent) as rank_value, count(c.id) as secondary_value "
                    + "from saas_commissions c join saas_leaders l on l.id = c.leader_id "
                    + "join saas_members m on m.id = l.member_id where c.tenant_id = :tenantId "
                    + "and c.created_at >= :since group by l.id, m.nickname order by rank_value desc";
            case "COMMUNITY" -> "select c.id, c.name, sum(o.pay_amount_cent - coalesce(o.refunded_amount_cent,0)) as rank_value, "
                    + "count(o.id) as secondary_value from saas_orders o "
                    + "join saas_pickup_points p on p.id = o.pickup_point_id "
                    + "join saas_communities c on c.id = p.community_id "
                    + "where o.tenant_id = :tenantId and o.paid_at is not null and o.paid_at >= :since "
                    + "and o.status <> 'REFUNDED' group by c.id, c.name order by rank_value desc";
            default -> throw new IllegalArgumentException("Unsupported ranking type");
        };
    }

    private String secondaryUnit(String type) {
        return switch (type) {
            case "PRODUCT" -> "件";
            case "LEADER" -> "单";
            case "MEMBER" -> "单";
            case "COMMUNITY" -> "单";
            default -> "";
        };
    }

    private String normalizeType(String type) {
        String normalized = type == null ? "" : type.trim().toUpperCase();
        if (!TYPES.contains(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "RANKING_TYPE", "榜单类型无效");
        }
        return normalized;
    }

    private Long number(Object value) {
        if (value == null) return 0L;
        return value instanceof Number number ? number.longValue() : Long.parseLong(value.toString());
    }

    private String text(Object value) {
        return value == null ? "" : value.toString();
    }
}
