package com.linlituan.saas.order;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.coupon.Coupon;
import com.linlituan.saas.coupon.CouponService;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.member.PointsLedgerEntry;
import com.linlituan.saas.member.PointsLedgerRepository;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.product.ProductSku;
import com.linlituan.saas.product.ProductSkuRepository;
import com.linlituan.saas.product.ProductBehaviorService;
import com.linlituan.saas.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final OrderRefundRepository refunds;
    private final ProductRepository products;
    private final ProductSkuRepository skus;
    private final ProductBehaviorService behavior;
    private final MemberRepository members;
    private final PointsLedgerRepository pointsLedger;
    private final AuditService audit;
    private final CouponService coupons;
    private final FulfillmentPort fulfillment;
    private final GroupBuyPricingPort groupBuys;
    private final PaymentModePort paymentModes;
    private final RefundGatewayPort refundGateway;
    private final List<OrderLifecycleListener> listeners;

    public OrderService(OrderRepository orders, OrderItemRepository items, OrderRefundRepository refunds,
                        ProductRepository products, ProductSkuRepository skus,
                        ProductBehaviorService behavior,
                        MemberRepository members, PointsLedgerRepository pointsLedger,
                        AuditService audit, CouponService coupons, FulfillmentPort fulfillment,
                        GroupBuyPricingPort groupBuys, PaymentModePort paymentModes,
                        RefundGatewayPort refundGateway, List<OrderLifecycleListener> listeners) {
        this.orders = orders;
        this.items = items;
        this.refunds = refunds;
        this.products = products;
        this.skus = skus;
        this.behavior = behavior;
        this.members = members;
        this.pointsLedger = pointsLedger;
        this.audit = audit;
        this.coupons = coupons;
        this.fulfillment = fulfillment;
        this.groupBuys = groupBuys;
        this.paymentModes = paymentModes;
        this.refundGateway = refundGateway;
        this.listeners = listeners;
    }

    @Transactional
    public Order createForMember(Long tenantId, Long memberId, MemberOrderDtos.CreateRequest request,
                                 String idempotencyKey) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ORDER_ITEMS", "订单商品不能为空");
        }
        String normalizedKey = normalizeKey(idempotencyKey);
        lockMember(tenantId, memberId);
        if (normalizedKey != null) {
            Order existing = orders.findByTenantIdAndIdempotencyKey(tenantId, normalizedKey).orElse(null);
            if (existing != null) {
                if (!memberId.equals(existing.getMemberId())) {
                    throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT", "幂等键已被其他订单使用");
                }
                return existing;
            }
        }
        if (request.groupBuyId() != null && request.items().size() != 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "GROUP_ORDER_ITEMS", "团购订单只能包含团购商品");
        }

        FulfillmentPort.FulfillmentInfo fulfillmentInfo = fulfillment.resolve(tenantId, memberId,
                request.deliveryType(), request.pickupPointId(), request.addressId());
        GroupBuyPricingPort.Quote groupQuote = request.groupBuyId() == null ? null
                : groupBuys.quote(tenantId, request.groupBuyId(), request.groupBuySessionId(), memberId,
                        request.items().get(0).productId(), request.items().get(0).skuId());

        List<OrderItem> lines = new ArrayList<>();
        long goodsAmount = 0;
        for (MemberOrderDtos.ItemRequest item : request.items()) {
            Product product = products.findByIdAndTenantIdForUpdate(item.productId(), tenantId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在"));
            if (!Boolean.TRUE.equals(product.getOnSale())) {
                throw new ApiException(HttpStatus.CONFLICT, "PRODUCT_OFFLINE", "商品已下架: " + product.getName());
            }
            int quantity = Math.max(1, item.quantity());
            ProductSku sku = resolveSkuForUpdate(tenantId, product, item.skuId());
            if (sku.getStock() < quantity) {
                throw new ApiException(HttpStatus.CONFLICT, "STOCK_SHORTAGE", "规格库存不足: " + product.getName());
            }
            long unitPrice = groupQuote == null ? sku.getPriceCent() : groupQuote.priceCent();
            sku.setStock(sku.getStock() - quantity);
            skus.save(sku);
            product.setStock(Math.max(0, product.getStock() - quantity));
            products.save(product);

            OrderItem line = new OrderItem();
            line.setProductId(product.getId());
            line.setProductName(product.getName());
            line.setSkuId(sku.getId());
            line.setSkuName(sku.getSpecName());
            line.setUnitPriceCent(unitPrice);
            line.setQuantity(quantity);
            line.setSubtotalCent(Math.multiplyExact(unitPrice, quantity));
            lines.add(line);
            goodsAmount = Math.addExact(goodsAmount, line.getSubtotalCent());
        }

        Coupon coupon = request.couponId() == null ? null
                : coupons.validateForCheckout(tenantId, request.couponId(), memberId, goodsAmount);
        long couponAmount = coupon == null ? 0 : Math.min(goodsAmount, coupon.getAmountCent());
        long payAmount = goodsAmount - couponAmount;

        Order order = new Order();
        order.setTenantId(tenantId);
        order.setMemberId(memberId);
        order.setOrderNo("NT" + System.currentTimeMillis() + UUID.randomUUID().toString()
                .replace("-", "").substring(0, 6).toUpperCase());
        order.setStatus("PENDING");
        order.setPaymentMode(paymentModes.mode(tenantId));
        order.setGoodsAmountCent(goodsAmount);
        order.setCouponId(request.couponId());
        order.setCouponAmountCent(couponAmount);
        order.setPayAmountCent(payAmount);
        order.setGroupBuyId(request.groupBuyId());
        order.setGroupBuySessionId(request.groupBuySessionId());
        order.setDeliveryType(fulfillmentInfo.deliveryType());
        order.setPickupPointId(fulfillmentInfo.pickupPointId());
        order.setPickupPointName(fulfillmentInfo.pickupPointName());
        order.setPickupAddress(fulfillmentInfo.pickupAddress());
        order.setReceiverName(fulfillmentInfo.receiverName());
        order.setReceiverPhone(fulfillmentInfo.receiverPhone());
        order.setDeliveryAddress(fulfillmentInfo.deliveryAddress());
        order.setLeaderId(fulfillmentInfo.leaderId());
        order.setRemark(trim(request.remark(), 200));
        order.setIdempotencyKey(normalizedKey);
        orders.save(order);

        for (OrderItem line : lines) {
            line.setOrderId(order.getId());
            items.save(line);
        }
        if (request.groupBuyId() != null) {
            groupBuys.attachOrder(tenantId, request.groupBuyId(), request.groupBuySessionId(), memberId,
                    order.getId(), order.getOrderNo());
        }
        if (coupon != null) {
            coupons.reserve(tenantId, coupon.getId(), memberId, order.getId());
        }
        audit(tenantId, "order.create", "order", String.valueOf(order.getId()),
                Map.of("orderNo", order.getOrderNo(), "amountCent", order.getPayAmountCent(),
                        "couponAmountCent", couponAmount));
        return order;
    }

    @Transactional
    public Order pay(Long tenantId, Long id) {
        Order order = lockOrder(tenantId, id);
        if ("PAID".equals(order.getStatus())) return order;
        if (!"PENDING".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "当前订单状态不允许支付");
        }
        order.setStatus("PAID");
        order.setPaidAt(Instant.now());
        orders.save(order);

        Member member = lockMember(tenantId, order.getMemberId());
        member.setTotalSpentCent(member.getTotalSpentCent() + order.getPayAmountCent());
        member.setOrderCount(member.getOrderCount() + 1);
        long earned = Math.max(0, order.getPayAmountCent() / 100);
        if (earned > 0) {
            member.setPoints(member.getPoints() + earned);
            PointsLedgerEntry entry = new PointsLedgerEntry();
            entry.setTenantId(tenantId);
            entry.setMemberId(member.getId());
            entry.setChangeAmount(earned);
            entry.setReason("订单消费返积分");
            entry.setRefId(order.getOrderNo());
            pointsLedger.save(entry);
        }
        members.save(member);
        for (OrderItem line : items.findByOrderId(order.getId())) {
            Product product = products.findByIdAndTenantIdForUpdate(line.getProductId(), tenantId).orElse(null);
            if (product != null) {
                product.setSales(product.getSales() + line.getQuantity());
                products.save(product);
            }
            if (line.getSkuId() != null) {
                ProductSku sku = skus.findForUpdate(line.getSkuId(), tenantId, line.getProductId()).orElse(null);
                if (sku != null) {
                    sku.setSales(sku.getSales() + line.getQuantity());
                    skus.save(sku);
                }
            }
            behavior.recordPurchase(order, line);
        }
        if (order.getCouponId() != null) {
            coupons.use(tenantId, order.getCouponId(), order.getId());
        }
        listeners.forEach(listener -> listener.onPaid(order));
        audit(tenantId, "order.pay", "order", String.valueOf(id),
                Map.of("orderNo", order.getOrderNo(), "amountCent", order.getPayAmountCent(), "pointsEarned", earned));
        return order;
    }

    @Transactional
    public Order deliver(Long tenantId, Long id, OrderDtos.DeliverRequest request) {
        Order order = lockOrder(tenantId, id);
        if (!"PAID".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "仅已支付订单可发货");
        }
        order.setStatus("DELIVERING");
        order.setDeliveredAt(Instant.now());
        order.setLogisticsCompany(trim(request.company(), 50));
        order.setLogisticsNo(trim(request.trackingNo(), 64));
        orders.save(order);
        audit(tenantId, "order.deliver", "order", String.valueOf(id),
                Map.of("orderNo", order.getOrderNo(), "company", order.getLogisticsCompany(),
                        "trackingNo", order.getLogisticsNo()));
        return order;
    }

    @Transactional
    public Order complete(Long tenantId, Long id) {
        Order order = lockOrder(tenantId, id);
        if (!"DELIVERING".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "仅配送中订单可确认完成");
        }
        order.setStatus("COMPLETED");
        order.setCompletedAt(Instant.now());
        orders.save(order);
        audit(tenantId, "order.complete", "order", String.valueOf(id), Map.of("orderNo", order.getOrderNo()));
        return order;
    }

    @Transactional
    public Order cancel(Long tenantId, Long id, String reason) {
        Order order = lockOrder(tenantId, id);
        if (!"PENDING".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "仅待支付订单可取消");
        }
        restoreInventory(tenantId, order);
        if (order.getCouponId() != null) {
            coupons.release(tenantId, order.getCouponId(), order.getId());
        }
        order.setStatus("CANCELLED");
        order.setCancelledAt(Instant.now());
        order.setRemark(trim(reason, 200));
        orders.save(order);
        listeners.forEach(listener -> listener.onCancelled(order));
        audit(tenantId, "order.cancel", "order", String.valueOf(id),
                Map.of("orderNo", order.getOrderNo(), "reason", order.getRemark()));
        return order;
    }

    @Transactional
    public OrderRefund refund(Long tenantId, Long id, Long amountCent, String reason, String idempotencyKey) {
        String normalizedKey = normalizeKey(idempotencyKey);
        if (normalizedKey != null) {
            OrderRefund existing = refunds.findByTenantIdAndIdempotencyKey(tenantId, normalizedKey).orElse(null);
            if (existing != null) return existing;
        }
        Order order = lockOrder(tenantId, id);
        if (!java.util.Set.of("PAID", "DELIVERING", "COMPLETED").contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "当前订单状态不支持退款");
        }
        long refunded = order.getRefundedAmountCent() == null ? 0 : order.getRefundedAmountCent();
        long processing = order.getRefundProcessingAmountCent() == null ? 0 : order.getRefundProcessingAmountCent();
        long refundable = order.getPayAmountCent() - refunded - processing;
        if (refundable <= 0) throw new ApiException(HttpStatus.CONFLICT, "REFUND_EXHAUSTED", "订单已全额退款");
        long target = amountCent == null ? refundable : amountCent;
        if (target <= 0 || target > refundable) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REFUND_AMOUNT", "退款金额超过可退金额");
        }
        String refundReason = reason == null || reason.isBlank() ? "用户申请退款" : trim(reason, 200);
        String refundNo = "RF" + sha256(order.getOrderNo() + "|" + target + "|" + refunded + "|" + processing)
                .substring(0, 32).toUpperCase();
        RefundGatewayPort.Result gatewayResult = refundGateway.refund(
                tenantId, order, refundNo, target, refundReason);

        OrderRefund refund = new OrderRefund();
        refund.setTenantId(tenantId);
        refund.setOrderId(order.getId());
        refund.setOrderNo(order.getOrderNo());
        refund.setRefundNo(refundNo);
        refund.setAmountCent(target);
        refund.setReason(refundReason);
        refund.setStatus(gatewayResult.successful() ? "SUCCESS" : "PROCESSING");
        refund.setIdempotencyKey(normalizedKey);
        if (gatewayResult.successful()) {
            refunds.save(refund);
            finishRefund(tenantId, order, refund);
        } else {
            order.setRefundProcessingAmountCent(processing + target);
            orders.save(order);
            refunds.save(refund);
        }
        audit(tenantId, "order.refund", "order", String.valueOf(id),
                Map.of("orderNo", order.getOrderNo(), "refundNo", refund.getRefundNo(),
                        "amountCent", target, "status", refund.getStatus()));
        return refund;
    }

    @Transactional
    public OrderRefund confirmRefund(Long tenantId, String refundNo, boolean success) {
        OrderRefund refund = refunds.findByTenantIdAndRefundNoForUpdate(tenantId, refundNo)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "退款记录不存在"));
        if (!"PROCESSING".equals(refund.getStatus())) return refund;
        Order order = lockOrder(tenantId, refund.getOrderId());
        long processing = Math.max(0,
                (order.getRefundProcessingAmountCent() == null ? 0 : order.getRefundProcessingAmountCent())
                        - refund.getAmountCent());
        order.setRefundProcessingAmountCent(processing);
        if (success) {
            refund.setStatus("SUCCESS");
            finishRefund(tenantId, order, refund);
        } else {
            refund.setStatus("FAILED");
            orders.save(order);
            refunds.save(refund);
            audit.recordAsSystem(tenantId, "order.refund.failed", "order", String.valueOf(order.getId()),
                    Map.of("refundNo", refundNo));
        }
        return refund;
    }

    private void finishRefund(Long tenantId, Order order, OrderRefund refund) {
        long refunded = (order.getRefundedAmountCent() == null ? 0 : order.getRefundedAmountCent())
                + refund.getAmountCent();
        order.setRefundedAmountCent(refunded);
        boolean full = refunded >= order.getPayAmountCent();
        if (full && !"REFUNDED".equals(order.getStatus())) {
            restoreInventory(tenantId, order);
            Member member = lockMember(tenantId, order.getMemberId());
            member.setTotalSpentCent(Math.max(0, member.getTotalSpentCent() - order.getPayAmountCent()));
            member.setOrderCount(Math.max(0, member.getOrderCount() - 1));
            long earned = Math.max(0, order.getPayAmountCent() / 100);
            if (earned > 0) {
                member.setPoints(member.getPoints() - earned);
                PointsLedgerEntry entry = new PointsLedgerEntry();
                entry.setTenantId(tenantId);
                entry.setMemberId(member.getId());
                entry.setChangeAmount(-earned);
                entry.setReason("全额退款扣回订单积分");
                entry.setRefId(order.getOrderNo());
                pointsLedger.save(entry);
            }
            members.save(member);
            if (order.getCouponId() != null) {
                coupons.restoreAfterRefund(tenantId, order.getCouponId(), order.getId());
            }
            order.setStatus("REFUNDED");
        }
        orders.save(order);
        refunds.save(refund);
        listeners.forEach(listener -> listener.onRefunded(order, refund.getAmountCent(), full));
        audit.recordAsSystem(tenantId, "order.refund.success", "order", String.valueOf(order.getId()),
                Map.of("refundNo", refund.getRefundNo(), "amountCent", refund.getAmountCent(), "full", full));
    }

    public Order lockOrder(Long tenantId, Long id) {
        return orders.findByIdAndTenantIdForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
    }

    private Member lockMember(Long tenantId, Long id) {
        return members.findByIdAndTenantIdForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "会员不存在"));
    }

    private void restoreInventory(Long tenantId, Order order) {
        for (OrderItem item : items.findByOrderId(order.getId())) {
            Product product = products.findByIdAndTenantIdForUpdate(item.getProductId(), tenantId).orElse(null);
            if (product == null) continue;
            product.setStock(product.getStock() + item.getQuantity());
            product.setSales(Math.max(0, product.getSales() - item.getQuantity()));
            products.save(product);
            if (item.getSkuId() != null) {
                ProductSku sku = skus.findForUpdate(item.getSkuId(), tenantId, item.getProductId()).orElse(null);
                if (sku != null) {
                    sku.setStock(sku.getStock() + item.getQuantity());
                    sku.setSales(Math.max(0, sku.getSales() - item.getQuantity()));
                    skus.save(sku);
                }
            }
        }
    }

    private ProductSku resolveSkuForUpdate(Long tenantId, Product product, Long skuId) {
        ProductSku sku;
        if (skuId == null) {
            sku = skus.findFirstByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(tenantId, product.getId())
                    .orElseGet(() -> createDefaultSku(product));
            sku = skus.findForUpdate(sku.getId(), tenantId, product.getId()).orElse(sku);
        } else {
            sku = skus.findForUpdate(skuId, tenantId, product.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "SKU_INVALID", "商品规格不存在"));
        }
        if (!Boolean.TRUE.equals(sku.getEnabled())) {
            throw new ApiException(HttpStatus.CONFLICT, "SKU_DISABLED", "商品规格已停用");
        }
        return sku;
    }

    private ProductSku createDefaultSku(Product product) {
        ProductSku sku = new ProductSku();
        sku.setTenantId(product.getTenantId());
        sku.setProductId(product.getId());
        sku.setSkuCode("DEFAULT-" + product.getId());
        sku.setSpecJson("{}");
        sku.setSpecName("默认规格");
        sku.setPriceCent(product.getPriceCent());
        sku.setOriginalPriceCent(product.getOriginalPriceCent());
        sku.setStock(product.getStock());
        sku.setSales(product.getSales());
        sku.setImageUrl(product.getImageUrl());
        sku.setEnabled(true);
        return skus.saveAndFlush(sku);
    }

    private void audit(Long tenantId, String action, String resource, String resourceId, Object detail) {
        if (TenantContext.optional().isPresent()) {
            audit.record(action, resource, resourceId, detail);
        } else {
            audit.recordAsSystem(tenantId, action, resource, resourceId, detail);
        }
    }

    private String normalizeKey(String value) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(96, trimmed.length()));
    }

    private String trim(String value, int max) {
        return value == null ? "" : value.trim().substring(0, Math.min(max, value.trim().length()));
    }

    private String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (byte b : hash) out.append(String.format("%02x", b));
            return out.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
