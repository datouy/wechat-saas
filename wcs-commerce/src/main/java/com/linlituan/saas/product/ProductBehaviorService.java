package com.linlituan.saas.product;

import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderItem;
import com.linlituan.saas.order.OrderItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.ZoneId;

@Service
public class ProductBehaviorService {
    private static final Logger log = LoggerFactory.getLogger(ProductBehaviorService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private final ProductBehaviorEventRepository events;
    private final OrderItemRepository orderItems;
    private final com.linlituan.saas.member.PrivacyConsentService privacy;
    private final JdbcTemplate jdbc;

    public ProductBehaviorService(ProductBehaviorEventRepository events, JdbcTemplate jdbc,
                                  OrderItemRepository orderItems,
                                  com.linlituan.saas.member.PrivacyConsentService privacy) {
        this.events = events;
        this.jdbc = jdbc;
        this.orderItems = orderItems;
        this.privacy = privacy;
    }

    @Transactional
    public void recordView(Long tenantId, Long memberId, Long productId, Long skuId) {
        record(tenantId, memberId, productId, skuId, "VIEW", 1, null, 0L);
    }

    @Transactional
    public void recordCartAdd(Long tenantId, Long memberId, Long productId, Long skuId, int quantity) {
        record(tenantId, memberId, productId, skuId, "CART_ADD", Math.max(1, quantity), null, 0L);
    }

    @Transactional
    public void recordPurchase(Order order, OrderItem item) {
        boolean repurchase = orderItems.countPreviousPurchases(order.getTenantId(), order.getMemberId(),
                item.getProductId(), order.getId()) > 0;
        record(order.getTenantId(), order.getMemberId(), item.getProductId(), item.getSkuId(),
                repurchase ? "REPURCHASE" : "PURCHASE", item.getQuantity(), order.getId(), item.getSubtotalCent());
    }

    private void record(Long tenantId, Long memberId, Long productId, Long skuId, String type,
                        int quantity, Long orderId, long revenueCent) {
        try {
            ProductBehaviorEvent event = new ProductBehaviorEvent();
            event.setTenantId(tenantId);
            event.setMemberId(privacy.allows(tenantId, memberId, "personalization") ? memberId : null);
            event.setProductId(productId);
            event.setSkuId(skuId);
            event.setEventType(type);
            event.setQuantity(quantity);
            event.setOrderId(orderId);
            events.save(event);

            LocalDate today = LocalDate.now(ZONE);
            long views = "VIEW".equals(type) ? quantity : 0;
            long cartAdds = "CART_ADD".equals(type) ? quantity : 0;
            long purchases = "PURCHASE".equals(type) ? quantity : 0;
            long repurchases = "REPURCHASE".equals(type) ? quantity : 0;
            // One atomic statement handles both the first hit of the day and every later hit.
            // A read-modify-write sequence lost increments and could fail the caller on the unique key.
            jdbc.update("insert into saas_product_metrics_daily "
                            + "(tenant_id, product_id, metric_date, views, cart_adds, purchases, repurchases, "
                            + "revenue_cent, created_at, updated_at) values (?, ?, ?, ?, ?, ?, ?, ?, current_timestamp, current_timestamp) "
                            + "on duplicate key update views = views + ?, cart_adds = cart_adds + ?, "
                            + "purchases = purchases + ?, repurchases = repurchases + ?, "
                            + "revenue_cent = revenue_cent + ?, updated_at = current_timestamp",
                    tenantId, productId, java.sql.Date.valueOf(today), views, cartAdds, purchases, repurchases,
                    revenueCent, views, cartAdds, purchases, repurchases, revenueCent);
        } catch (Exception ex) {
            log.warn("Unable to record product behavior {} for product {}: {}", type, productId, ex.getMessage());
        }
    }
}
