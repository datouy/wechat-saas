package com.linlituan.saas.product;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderItem;
import com.linlituan.saas.order.OrderItemRepository;
import com.linlituan.saas.order.OrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class ProductReviewService {
    private final ProductReviewRepository reviews;
    private final ProductRepository products;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final ObjectMapper objectMapper;

    public ProductReviewService(ProductReviewRepository reviews, ProductRepository products,
                                OrderRepository orders, OrderItemRepository orderItems,
                                ObjectMapper objectMapper) {
        this.reviews = reviews;
        this.products = products;
        this.orders = orders;
        this.orderItems = orderItems;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ReviewDtos.View create(Long tenantId, Long memberId, ReviewDtos.CreateRequest request) {
        if (request == null || request.orderItemId() == null || request.rating() == null
                || request.content() == null || request.content().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "订单商品、评分和评价内容不能为空");
        }
        // This is deliberately the first read. It is a locking/current read, so a second
        // request waits for the first review and then its existence check sees the committed row.
        OrderItem item = orderItems.findByIdForUpdate(request.orderItemId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单商品不存在"));
        Order order = orders.findByIdAndTenantId(item.getOrderId(), tenantId)
                .filter(row -> row.getMemberId().equals(memberId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (!"COMPLETED".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "订单完成后才能评价");
        }
        if (reviews.existsByOrderItemId(item.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "REVIEW_EXISTS", "该商品已评价");
        }
        ProductReview review = new ProductReview();
        review.setTenantId(tenantId);
        review.setMemberId(memberId);
        review.setOrderId(order.getId());
        review.setOrderItemId(item.getId());
        review.setProductId(item.getProductId());
        review.setSkuId(item.getSkuId());
        review.setRating(Math.min(5, Math.max(1, request.rating())));
        review.setContent(request.content().trim());
        review.setImagesJson(write(request.images()));
        review.setStatus("PENDING");
        return view(reviews.save(review));
    }

    public List<ReviewDtos.View> approved(Long tenantId, Long productId) {
        products.findByIdAndTenantId(productId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在"));
        return reviews.findByTenantIdAndProductIdAndStatusOrderByCreatedAtDesc(tenantId, productId, "APPROVED")
                .stream().map(this::view).toList();
    }

    public List<ReviewDtos.View> adminList(Long tenantId) {
        return adminList(tenantId, 0, 100);
    }

    public List<ReviewDtos.View> adminList(Long tenantId, int page, int size) {
        return reviews.findByTenantIdOrderByCreatedAtDesc(tenantId,
                        org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size))))
                .getContent().stream().map(this::view).toList();
    }

    @Transactional
    public ReviewDtos.View moderate(Long tenantId, Long id, String status) {
        String value = status == null ? "" : status.toUpperCase();
        if (!java.util.Set.of("APPROVED", "REJECTED", "PENDING").contains(value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REVIEW_STATUS", "评价状态无效");
        }
        ProductReview review = reviews.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "评价不存在"));
        review.setStatus(value);
        return view(reviews.save(review));
    }

    @Transactional
    public ReviewDtos.View reply(Long tenantId, Long id, String content) {
        ProductReview review = reviews.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "评价不存在"));
        review.setMerchantReply(content.trim().substring(0, Math.min(500, content.trim().length())));
        review.setRepliedAt(Instant.now());
        return view(reviews.save(review));
    }

    private ReviewDtos.View view(ProductReview review) {
        return new ReviewDtos.View(review.getId(), review.getMemberId(), review.getOrderId(),
                review.getOrderItemId(), review.getProductId(), review.getSkuId(), review.getRating(),
                review.getContent(), read(review.getImagesJson()), review.getStatus(),
                review.getMerchantReply(), review.getRepliedAt(), review.getCreatedAt());
    }

    private String write(List<String> images) {
        try { return objectMapper.writeValueAsString(images == null ? List.of() : images); }
        catch (Exception ex) { return "[]"; }
    }

    private List<String> read(String json) {
        try { return objectMapper.readValue(json == null ? "[]" : json, new TypeReference<>() {}); }
        catch (Exception ex) { return List.of(); }
    }
}
