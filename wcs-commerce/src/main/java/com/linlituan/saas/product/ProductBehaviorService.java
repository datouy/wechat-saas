package com.linlituan.saas.product;

import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderItem;
import com.linlituan.saas.order.OrderItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;

@Service
public class ProductBehaviorService {
    private static final Logger log = LoggerFactory.getLogger(ProductBehaviorService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private final ProductBehaviorEventRepository events;
    private final ProductMetricDailyRepository metrics;
    private final OrderItemRepository orderItems;

    public ProductBehaviorService(ProductBehaviorEventRepository events,
                                  ProductMetricDailyRepository metrics,
                                  OrderItemRepository orderItems) {
        this.events = events;
        this.metrics = metrics;
        this.orderItems = orderItems;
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
            event.setMemberId(memberId);
            event.setProductId(productId);
            event.setSkuId(skuId);
            event.setEventType(type);
            event.setQuantity(quantity);
            event.setOrderId(orderId);
            events.save(event);

            LocalDate today = LocalDate.now(ZONE);
            ProductMetricDaily metric = metrics.findByTenantIdAndProductIdAndMetricDate(
                    tenantId, productId, today).orElseGet(() -> {
                ProductMetricDaily created = new ProductMetricDaily();
                created.setTenantId(tenantId);
                created.setProductId(productId);
                created.setMetricDate(today);
                return created;
            });
            switch (type) {
                case "VIEW" -> metric.setViews(metric.getViews() + quantity);
                case "CART_ADD" -> metric.setCartAdds(metric.getCartAdds() + quantity);
                case "PURCHASE" -> metric.setPurchases(metric.getPurchases() + quantity);
                case "REPURCHASE" -> metric.setRepurchases(metric.getRepurchases() + quantity);
                default -> { }
            }
            metric.setRevenueCent(metric.getRevenueCent() + revenueCent);
            metrics.save(metric);
        } catch (Exception ex) {
            log.warn("Unable to record product behavior {} for product {}: {}", type, productId, ex.getMessage());
        }
    }
}
