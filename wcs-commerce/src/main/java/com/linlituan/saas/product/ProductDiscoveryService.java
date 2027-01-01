package com.linlituan.saas.product;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ProductDiscoveryService {
    private final ProductMetricDailyRepository metrics;
    private final ProductBehaviorEventRepository events;
    private final ProductRepository products;
    private final ProductService productService;
    private final com.linlituan.saas.order.OrderItemRepository orderItems;
    private final com.linlituan.saas.member.PrivacyConsentService privacy;

    public ProductDiscoveryService(ProductMetricDailyRepository metrics,
                                   ProductBehaviorEventRepository events,
                                   ProductRepository products, ProductService productService,
                                   com.linlituan.saas.order.OrderItemRepository orderItems,
                                   com.linlituan.saas.member.PrivacyConsentService privacy) {
        this.metrics = metrics;
        this.events = events;
        this.products = products;
        this.productService = productService;
        this.orderItems = orderItems;
        this.privacy = privacy;
    }

    public List<ProductDtos.ProductView> hot(Long tenantId, int days, int limit) {
        int safeDays = Math.min(365, Math.max(1, days));
        int safeLimit = Math.min(50, Math.max(1, limit));
        List<Long> ids = metrics.findScores(tenantId, LocalDate.now().minusDays(safeDays - 1L)).stream()
                .map(ProductMetricDailyRepository.ProductScore::getProductId).limit(safeLimit).toList();
        return rankedProducts(tenantId, ids);
    }

    public List<ProductDtos.ProductView> recommendations(Long tenantId, Long memberId, int limit) {
        int safeLimit = Math.min(50, Math.max(1, limit));
        if (!privacy.allows(tenantId, memberId, "personalization")) {
            return hot(tenantId, 30, safeLimit);
        }
        List<ProductBehaviorEvent> recent = events
                .findTop20ByTenantIdAndMemberIdAndCreatedAtAfterOrderByCreatedAtDesc(
                        tenantId, memberId, Instant.now().minus(30, ChronoUnit.DAYS));
        Set<Long> categoryIds = new LinkedHashSet<>();
        for (ProductBehaviorEvent event : recent) {
            products.findByIdAndTenantId(event.getProductId(), tenantId)
                    .map(Product::getCategoryId).filter(java.util.Objects::nonNull).ifPresent(categoryIds::add);
            if (categoryIds.size() >= 3) break;
        }
        Set<Long> purchased = new LinkedHashSet<>(orderItems.findPurchasedProductIds(tenantId, memberId));
        List<Product> candidates;
        if (!categoryIds.isEmpty()) {
            candidates = purchased.isEmpty()
                    ? products.findTop20ByTenantIdAndOnSaleTrueAndCategoryIdInOrderBySalesDesc(tenantId, categoryIds)
                    : products.findTop20ByTenantIdAndOnSaleTrueAndCategoryIdInAndIdNotInOrderBySalesDesc(
                            tenantId, categoryIds, purchased);
        } else {
            candidates = products.findTop20ByTenantIdAndOnSaleTrueOrderBySalesDesc(tenantId);
        }
        return candidates.stream().filter(product -> !purchased.contains(product.getId()))
                .limit(safeLimit).map(productService::summaryView).toList();
    }

    private List<ProductDtos.ProductView> rankedProducts(Long tenantId, List<Long> ids) {
        Map<Long, Product> found = new HashMap<>();
        products.findByIdInAndTenantId(ids, tenantId).forEach(product -> found.put(product.getId(), product));
        return ids.stream().map(found::get).filter(java.util.Objects::nonNull)
                .filter(product -> Boolean.TRUE.equals(product.getOnSale()))
                .map(productService::summaryView).toList();
    }
}
