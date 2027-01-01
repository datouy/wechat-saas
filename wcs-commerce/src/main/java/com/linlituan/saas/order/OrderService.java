package com.linlituan.saas.order;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.cart.CartDtos;
import com.linlituan.saas.coupon.Coupon;
import com.linlituan.saas.coupon.CouponService;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.member.PointsLedgerEntry;
import com.linlituan.saas.member.PointsLedgerRepository;
import com.linlituan.saas.membership.MemberLevelService;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.product.ProductSku;
import com.linlituan.saas.product.ProductSkuRepository;
import com.linlituan.saas.product.ProductBehaviorService;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.shipping.ShippingDtos;
import com.linlituan.saas.shipping.ShippingService;
import com.linlituan.saas.shipping.LogisticsService;
import com.linlituan.saas.promotion.PromotionService;
import com.linlituan.saas.inventory.Warehouse;
import com.linlituan.saas.inventory.OrderInventoryService;
import com.linlituan.saas.risk.RiskControlService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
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
    private final ShippingService shipping;
    private final LogisticsService logistics;
    private final PromotionService promotions;
    private final MemberLevelService memberLevels;
    private final OrderInventoryService inventory;
    private final OrderRefundCoordinator refundCoordinator;
    private final com.linlituan.saas.inventory.TenantInventoryProvisioning inventoryProvisioning;
    private final RiskControlService risk;
    private final List<OrderLifecycleListener> listeners;
    private final List<PaymentClosePort> paymentClosePorts;

    public OrderService(OrderRepository orders, OrderItemRepository items, OrderRefundRepository refunds,
                        ProductRepository products, ProductSkuRepository skus,
                        ProductBehaviorService behavior,
                        MemberRepository members, PointsLedgerRepository pointsLedger,
                        AuditService audit, CouponService coupons, FulfillmentPort fulfillment,
                        GroupBuyPricingPort groupBuys, PaymentModePort paymentModes,
                        ShippingService shipping,
                        LogisticsService logistics,
                        PromotionService promotions,
                        MemberLevelService memberLevels,
                        OrderInventoryService inventory,
                        OrderRefundCoordinator refundCoordinator,
                        com.linlituan.saas.inventory.TenantInventoryProvisioning inventoryProvisioning,
                        RiskControlService risk,
                        List<OrderLifecycleListener> listeners,
                        List<PaymentClosePort> paymentClosePorts) {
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
        this.shipping = shipping;
        this.logistics = logistics;
        this.promotions = promotions;
        this.memberLevels = memberLevels;
        this.inventory = inventory;
        this.refundCoordinator = refundCoordinator;
        this.inventoryProvisioning = inventoryProvisioning;
        this.risk = risk;
        this.listeners = listeners;
        this.paymentClosePorts = paymentClosePorts;
    }

    @Transactional
    public Order createForMember(Long tenantId, Long memberId, MemberOrderDtos.CreateRequest request,
                                 String idempotencyKey) {
        return createForMemberInternal(tenantId, memberId, request, idempotencyKey, false);
    }

    @Transactional
    public Order createForMember(Long tenantId, Long memberId, MemberOrderDtos.CreateRequest request,
                                 String idempotencyKey, boolean allowSeckill) {
        return createForMemberInternal(tenantId, memberId, request, idempotencyKey, allowSeckill);
    }

    @Transactional
    public MemberOrderDtos.QuoteView quoteForMember(Long tenantId, Long memberId,
                                                     MemberOrderDtos.CreateRequest request,
                                                     boolean allowSeckill) {
        validateRequest(request);
        CheckoutPricing pricing = calculateCheckout(tenantId, memberId, request, allowSeckill, false);
        List<MemberOrderDtos.QuoteItem> quoteItems = pricing.lines().stream()
                .map(line -> new MemberOrderDtos.QuoteItem(line.item().getProductId(),
                        line.item().getProductName(), line.imageUrl(), line.item().getSkuId(),
                        line.item().getSkuName(), line.originalUnitPriceCent(), line.item().getUnitPriceCent(),
                        line.item().getQuantity(), line.item().getSubtotalCent()))
                .toList();
        long discountAmount = Math.addExact(Math.addExact(pricing.priceDiscountCent(), pricing.couponAmountCent()),
                Math.addExact(pricing.fullReductionDiscountCent(), pricing.memberDiscountCent()));
        return new MemberOrderDtos.QuoteView(quoteItems, pricing.goodsAmountCent(), pricing.priceDiscountCent(),
                pricing.couponAmountCent(), pricing.fullReductionDiscountCent(), pricing.memberDiscountCent(),
                discountAmount, pricing.shippingFeeCent(), pricing.payAmountCent(),
                pricing.fulfillmentInfo().deliveryType(), pricing.fulfillmentInfo().pickupPointName(),
                pricing.fulfillmentInfo().pickupAddress(), pricing.fulfillmentInfo().deliveryAddress());
    }

    private Order createForMemberInternal(Long tenantId, Long memberId, MemberOrderDtos.CreateRequest request,
                                          String idempotencyKey, boolean allowSeckill) {
        validateRequest(request);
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
        CheckoutPricing pricing = calculateCheckout(tenantId, memberId, request, allowSeckill, true);
        List<OrderItem> lines = pricing.lines().stream().map(PricedLine::item).toList();
        FulfillmentPort.FulfillmentInfo fulfillmentInfo = pricing.fulfillmentInfo();

        Order order = new Order();
        order.setTenantId(tenantId);
        order.setMemberId(memberId);
        order.setOrderNo("NT" + System.currentTimeMillis() + UUID.randomUUID().toString()
                .replace("-", "").substring(0, 6).toUpperCase());
        order.setStatus("PENDING");
        order.setPaymentMode(paymentModes.mode(tenantId));
        order.setGoodsAmountCent(pricing.goodsAmountCent());
        order.setShippingFeeCent(pricing.shippingFeeCent());
        order.setShippingTemplateId(pricing.shippingQuote().templateId());
        order.setCouponId(request.couponId());
        order.setCouponAmountCent(pricing.couponAmountCent());
        order.setPayAmountCent(pricing.payAmountCent());
        order.setGroupBuyId(request.groupBuyId());
        order.setGroupBuySessionId(request.groupBuySessionId());
        if (pricing.promotionQuote() != null) {
            order.setMarketingType(pricing.promotionQuote().activityType());
            order.setMarketingActivityId(pricing.promotionQuote().activityId());
            order.setMarketingDiscountCent(pricing.priceDiscountCent());
        } else if (pricing.fullReduction() != null && pricing.fullReductionDiscountCent() > 0) {
            order.setMarketingType("FULL_REDUCTION");
            order.setMarketingActivityId(pricing.fullReduction().ruleId());
            order.setMarketingDiscountCent(pricing.fullReductionDiscountCent());
        }
        order.setMemberLevelId(pricing.memberBenefits().levelId());
        order.setMemberLevelName(pricing.memberBenefits().levelName());
        order.setMemberDiscountCent(pricing.memberDiscountCent());
        if ("PICKUP".equals(fulfillmentInfo.deliveryType())) {
            order.setPickupCode("PK" + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 10).toUpperCase());
        }
        order.setDeliveryType(fulfillmentInfo.deliveryType());
        order.setPickupPointId(fulfillmentInfo.pickupPointId());
        order.setPickupPointName(fulfillmentInfo.pickupPointName());
        order.setPickupAddress(fulfillmentInfo.pickupAddress());
        order.setReceiverName(fulfillmentInfo.receiverName());
        order.setReceiverPhone(fulfillmentInfo.receiverPhone());
        order.setDeliveryAddress(fulfillmentInfo.deliveryAddress());
        order.setLeaderId(fulfillmentInfo.leaderId());
        Warehouse warehouse = inventoryProvisioning.requireDefault(tenantId);
        order.setStoreId(warehouse.getStoreId());
        order.setWarehouseId(warehouse.getId());
        order.setRemark(trim(request.remark(), 200));
        order.setIdempotencyKey(normalizedKey);
        orders.save(order);
        if (pricing.promotionQuote() != null) {
            promotions.reserve(tenantId, pricing.promotionQuote(), request.items().get(0).quantity());
        }

        for (OrderItem line : lines) {
            line.setOrderId(order.getId());
            items.save(line);
        }
        inventory.reserve(order, lines);
        if (request.groupBuyId() != null) {
            groupBuys.attachOrder(tenantId, request.groupBuyId(), request.groupBuySessionId(), memberId,
                    order.getId(), order.getOrderNo());
        }
        if (pricing.coupon() != null) {
            coupons.reserve(tenantId, pricing.coupon().getId(), memberId, order.getId());
        }
        audit(tenantId, "order.create", "order", String.valueOf(order.getId()),
                Map.of("orderNo", order.getOrderNo(), "amountCent", order.getPayAmountCent(),
                        "couponAmountCent", pricing.couponAmountCent()));
        return order;
    }

    private CheckoutPricing calculateCheckout(Long tenantId, Long memberId, MemberOrderDtos.CreateRequest request,
                                               boolean allowSeckill, boolean lockForCheckout) {
        if (!lockForCheckout) {
            members.findByIdAndTenantId(memberId, tenantId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "会员不存在"));
        }
        FulfillmentPort.FulfillmentInfo fulfillmentInfo = fulfillment.resolve(tenantId, memberId,
                request.deliveryType(), request.pickupPointId(), request.addressId());
        GroupBuyPricingPort.Quote groupQuote = request.groupBuyId() == null ? null
                : groupBuys.quote(tenantId, request.groupBuyId(), request.groupBuySessionId(), memberId,
                        request.items().get(0).productId(), request.items().get(0).skuId());
        PromotionService.PromotionQuote promotionQuote = groupQuote == null && request.items().size() == 1
                ? promotions.quote(tenantId, memberId, request.items().get(0).productId(),
                        request.items().get(0).skuId(), allowSeckill) : null;

        List<PricedLine> pricedLines = new ArrayList<>();
        long goodsAmount = 0;
        long priceDiscount = 0;
        for (MemberOrderDtos.ItemRequest item : request.items()) {
            if (item == null || item.productId() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "ORDER_ITEMS", "请选择订单商品");
            }
            if (item.quantity() < 1 || item.quantity() > CartDtos.MAX_LINE_QUANTITY) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "ORDER_QUANTITY",
                        "商品数量必须在 1 到 " + CartDtos.MAX_LINE_QUANTITY + " 之间");
            }
            Product product = (lockForCheckout
                    ? products.findByIdAndTenantIdForUpdate(item.productId(), tenantId)
                    : products.findByIdAndTenantId(item.productId(), tenantId))
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在"));
            if (!Boolean.TRUE.equals(product.getOnSale())) {
                throw new ApiException(HttpStatus.CONFLICT, "PRODUCT_OFFLINE", "商品已下架: " + product.getName());
            }
            ProductSku sku = resolveSku(tenantId, product, item.skuId(), lockForCheckout);
            if (sku.getStock() < item.quantity()) {
                throw new ApiException(HttpStatus.CONFLICT, "STOCK_SHORTAGE", "规格库存不足: " + product.getName());
            }
            long normalPrice = sku.getPriceCent();
            long unitPrice = groupQuote != null ? groupQuote.priceCent()
                    : (promotionQuote != null ? promotionQuote.priceCent() : normalPrice);
            OrderItem line = new OrderItem();
            line.setProductId(product.getId());
            line.setProductName(product.getName());
            line.setSkuId(sku.getId());
            line.setSkuName(sku.getSpecName());
            line.setUnitPriceCent(unitPrice);
            line.setQuantity(item.quantity());
            line.setSubtotalCent(Math.multiplyExact(unitPrice, item.quantity()));
            pricedLines.add(new PricedLine(line, sku.getImageUrl() == null || sku.getImageUrl().isBlank()
                    ? product.getImageUrl() : sku.getImageUrl(), normalPrice));
            goodsAmount = Math.addExact(goodsAmount, line.getSubtotalCent());
            priceDiscount = Math.addExact(priceDiscount,
                    Math.multiplyExact(Math.max(0, normalPrice - unitPrice), item.quantity()));
        }

        Coupon coupon = request.couponId() == null ? null
                : coupons.validateForCheckout(tenantId, request.couponId(), memberId, goodsAmount);
        long couponAmount = coupon == null ? 0 : Math.min(goodsAmount, coupon.getAmountCent());
        PromotionService.FullReductionResult reduction = promotions.bestReduction(tenantId, goodsAmount);
        long reductionAmount = reduction == null ? 0
                : Math.min(goodsAmount - couponAmount, reduction.discountCent());
        ShippingDtos.Quote shippingQuote = shipping.quote(tenantId, fulfillmentInfo, goodsAmount);
        long discountedGoods = goodsAmount - couponAmount - reductionAmount;
        MemberLevelService.CheckoutBenefits memberBenefits = memberLevels.checkoutBenefits(tenantId, memberId);
        long memberPrice = memberBenefits.discounted(discountedGoods);
        long memberDiscount = discountedGoods - memberPrice;
        long shippingFee = memberBenefits.freeShipping() ? 0L : shippingQuote.feeCent();
        long payAmount = memberPrice + shippingFee;
        return new CheckoutPricing(pricedLines, goodsAmount, priceDiscount, couponAmount,
                reductionAmount, memberDiscount, shippingFee, payAmount, fulfillmentInfo, coupon,
                promotionQuote, reduction, memberBenefits, shippingQuote);
    }

    private void validateRequest(MemberOrderDtos.CreateRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ORDER_ITEMS", "订单商品不能为空");
        }
        if (request.items().size() > 50) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ORDER_ITEMS", "单个订单最多包含 50 种商品");
        }
        if (request.groupBuyId() != null && request.items().size() != 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "GROUP_ORDER_ITEMS", "团购订单只能包含团购商品");
        }
    }

    @Transactional
    public Order pay(Long tenantId, Long id) {
        Order order = lockOrder(tenantId, id);
        if ("PAID".equals(order.getStatus())) return order;
        order.setStatus(OrderStatus.valueOf(order).requireNext(OrderStatus.PAID).name());
        order.setPaidAt(Instant.now());
        orders.save(order);
        inventory.confirmPaid(order);
        logistics.addSystem(tenantId, id, null, null, "订单已支付", "PAID");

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
        if (request == null || request.company() == null || request.company().isBlank()
                || request.trackingNo() == null || request.trackingNo().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "物流公司和物流单号不能为空");
        }
        if (!"PAID".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "仅已支付订单可发货");
        }
        if ("PICKUP".equals(order.getDeliveryType())) {
            throw new ApiException(HttpStatus.CONFLICT, "DELIVERY_TYPE", "自提订单请使用自提码核销");
        }
        order.setStatus(OrderStatus.valueOf(order).requireNext(OrderStatus.DELIVERING).name());
        order.setDeliveredAt(Instant.now());
        order.setLogisticsCompany(trim(request.company(), 50));
        order.setLogisticsNo(trim(request.trackingNo(), 64));
        orders.save(order);
        logistics.addSystem(tenantId, id, order.getLogisticsCompany(), order.getLogisticsNo(),
                "商家已发货", "DELIVERING");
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
        order.setStatus(OrderStatus.valueOf(order).requireNext(OrderStatus.COMPLETED).name());
        order.setCompletedAt(Instant.now());
        orders.save(order);
        logistics.addSystem(tenantId, id, null, null, "订单已完成", "COMPLETED");
        audit(tenantId, "order.complete", "order", String.valueOf(id), Map.of("orderNo", order.getOrderNo()));
        return order;
    }

    @Transactional
    public Order verifyPickup(Long tenantId, Long id, String code) {
        Order order = lockOrder(tenantId, id);
        if (!"PICKUP".equals(order.getDeliveryType())) {
            throw new ApiException(HttpStatus.CONFLICT, "DELIVERY_TYPE", "该订单不是自提订单");
        }
        if (order.getPickupCode() == null || !order.getPickupCode().equalsIgnoreCase(trim(code, 32))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PICKUP_CODE", "核销码不正确");
        }
        if (order.getPickupVerifiedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "PICKUP_VERIFIED", "订单已经核销");
        }
        if (!java.util.Set.of("PAID", "DELIVERING").contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "当前订单状态不能核销");
        }
        order.setPickupVerifiedAt(Instant.now());
        order.setPickupVerifiedBy(TenantContext.require().userId());
        order.setStatus(OrderStatus.valueOf(order).requireNext(OrderStatus.COMPLETED).name());
        order.setCompletedAt(Instant.now());
        orders.save(order);
        logistics.addSystem(tenantId, id, null, null, "自提核销成功", "COMPLETED");
        audit(tenantId, "order.pickup-verify", "order", String.valueOf(id),
                Map.of("orderNo", order.getOrderNo(), "pickupCode", order.getPickupCode()));
        return order;
    }

    @Transactional
    public Order verifyPickupByCode(Long tenantId, String code) {
        if (code == null || code.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PICKUP_CODE", "请输入自提码");
        }
        Order order = orders.findByTenantIdAndPickupCode(tenantId, code.trim().toUpperCase())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PICKUP_CODE", "未找到对应自提订单"));
        return verifyPickup(tenantId, order.getId(), code);
    }

    @Transactional
    public List<Order> bulkDeliver(Long tenantId, List<OrderDtos.BulkDeliverItem> rows) {
        if (rows == null || rows.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请选择订单");
        List<Order> result = new ArrayList<>();
        for (OrderDtos.BulkDeliverItem row : rows) {
            if (row == null || row.orderId() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "发货清单中存在空订单");
            }
            result.add(deliver(tenantId, row.orderId(), new OrderDtos.DeliverRequest(row.company(), row.trackingNo())));
        }
        return result;
    }

    public String pickupCode(Long tenantId, Long memberId, Long orderId) {
        Order order = orders.findByIdAndTenantId(orderId, tenantId)
                .filter(item -> item.getMemberId().equals(memberId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (order.getPickupCode() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PICKUP_NOT_AVAILABLE", "该订单不是自提订单");
        }
        if (!java.util.Set.of("PAID", "DELIVERING").contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "订单支付后才能出示自提码");
        }
        if (order.getPickupVerifiedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "PICKUP_VERIFIED", "订单已经核销");
        }
        return order.getPickupCode();
    }

    @Transactional
    public Order cancel(Long tenantId, Long id, String reason) {
        Order order = lockOrder(tenantId, id);
        if (!"PENDING".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "仅待支付订单可取消");
        }
        closePaymentAfterCommit(tenantId, order);
        restoreInventory(tenantId, order);
        if (order.getCouponId() != null) {
            coupons.release(tenantId, order.getCouponId(), order.getId());
        }
        order.setStatus(OrderStatus.valueOf(order).requireNext(OrderStatus.CANCELLED).name());
        order.setCancelledAt(Instant.now());
        order.setRemark(trim(reason, 200));
        orders.save(order);
        promotions.release(tenantId, order.getMarketingType(), order.getMarketingActivityId(),
                order.getMemberId(), order.getId(), totalQuantity(order));
        listeners.forEach(listener -> listener.onCancelled(order));
        audit(tenantId, "order.cancel", "order", String.valueOf(id),
                Map.of("orderNo", order.getOrderNo(), "reason", order.getRemark()));
        return order;
    }

    public OrderRefund refund(Long tenantId, Long id, Long amountCent, String reason, String idempotencyKey) {
        return refundCoordinator.request(tenantId, id, amountCent, reason, idempotencyKey);
    }

    public OrderRefund refund(Long tenantId, Long id, Long amountCent, String reason, String idempotencyKey,
                              Boolean restoreStock) {
        return refundCoordinator.request(tenantId, id, amountCent, reason, idempotencyKey, restoreStock);
    }

    public OrderRefund retryFailedRefund(Long tenantId, Long id, Long refundId) {
        return refundCoordinator.retryFailed(tenantId, id, refundId);
    }

    public OrderRefund findRefund(Long tenantId, Long refundId) {
        return refundCoordinator.findByIdAndTenant(refundId, tenantId);
    }

    public List<OrderRefund> refundsForOrder(Long tenantId, Long orderId) {
        return refunds.findByTenantIdAndOrderIdOrderByCreatedAtDesc(tenantId, orderId);
    }

    /** Merchant-triggered active query for a real WeChat payment that is still PENDING locally. */
    public Order syncWechatPayment(Long tenantId, Long orderId) {
        Order order = lockOrder(tenantId, orderId);
        if (!"WECHAT".equals(order.getPaymentMode()) || !"PENDING".equals(order.getStatus())) return order;
        return order;
    }

    public void restoreStockForItem(Long tenantId, Long orderId, Long orderItemId, int quantity) {
        if (orderItemId == null || quantity <= 0) return;
        Order order = lockOrder(tenantId, orderId);
        int units = inventory.restoreForItems(tenantId, order, List.of(orderItemId));
        if (units == 0 && !inventory.hasReservations(tenantId, orderId)) {
            // Legacy order without warehouse reservations.
            Product product = items.findByOrderId(orderId).stream()
                    .filter(line -> line.getId().equals(orderItemId))
                    .findFirst().flatMap(line -> products.findByIdAndTenantIdForUpdate(line.getProductId(), tenantId))
                    .orElse(null);
            if (product != null) {
                product.setStock(product.getStock() + quantity);
                product.setSales(Math.max(0, product.getSales() - quantity));
                products.save(product);
            }
        }
    }

    @Transactional
    public void registerLatePayment(Long tenantId, Long id) {
        Order order = lockOrder(tenantId, id);
        if (!"CANCELLED".equals(order.getStatus())) return;
        if (order.getLatePaymentAt() != null) return;
        Instant now = Instant.now();
        order.setPaidAt(now);
        order.setLatePaymentAt(now);
        orders.save(order);
        listeners.forEach(listener -> listener.onLatePaid(order));
        audit(tenantId, "order.late-payment", "order", String.valueOf(id),
                Map.of("orderNo", order.getOrderNo(), "amountCent", order.getPayAmountCent()));
    }

    public OrderRefund compensateLatePayment(Long tenantId, Long id) {
        registerLatePayment(tenantId, id);
        String key = "late-payment-" + id;
        OrderRefund existing = refunds.findByTenantIdAndIdempotencyKey(tenantId, key).orElse(null);
        if (existing != null && "FAILED".equals(existing.getStatus())) {
            // Reuse the normal failed-refund transition so the order's in-flight refund amount
            // and the refund row are restored atomically before the same refund number is retried.
            return refundCoordinator.retryFailed(tenantId, id, existing.getId());
        }
        if (existing != null) return existing;
        return refundCoordinator.requestLatePayment(tenantId, id, null,
                "订单取消后收到迟到支付，自动原路退款", key);
    }

    @Transactional
    public void markPaymentReconciled(Long tenantId, Long id) {
        Order order = lockOrder(tenantId, id);
        if (order.getPaymentReconciledAt() == null) {
            order.setPaymentReconciledAt(Instant.now());
            orders.save(order);
        }
    }

    @Transactional
    public OrderRefund confirmRefund(Long tenantId, String refundNo, boolean success) {
        return confirmRefund(tenantId, refundNo, success, null);
    }

    @Transactional
    public OrderRefund confirmRefund(Long tenantId, String refundNo, boolean success, String errorMessage) {
        OrderRefund snapshot = refunds.findByTenantIdAndRefundNo(tenantId, refundNo)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "退款记录不存在"));
        Order order = lockOrder(tenantId, snapshot.getOrderId());
        OrderRefund refund = refunds.findByTenantIdAndRefundNoForUpdate(tenantId, refundNo)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "退款记录不存在"));
        if (!"PROCESSING".equals(refund.getStatus()) && !"SUBMITTING".equals(refund.getStatus())) return refund;
        long processing = Math.max(0,
                (order.getRefundProcessingAmountCent() == null ? 0 : order.getRefundProcessingAmountCent())
                        - refund.getAmountCent());
        order.setRefundProcessingAmountCent(processing);
        if (success) {
            refund.setStatus("SUCCESS");
            refund.setCompletedAt(Instant.now());
            finishRefund(tenantId, order, refund);
        } else {
            refund.setStatus("FAILED");
            refund.setErrorMessage(errorMessage);
            orders.save(order);
            refunds.save(refund);
            audit.recordAsSystem(tenantId, "order.refund.failed", "order", String.valueOf(order.getId()),
                    Map.of("refundNo", refundNo));
        }
        for (OrderLifecycleListener listener : listeners) {
            // Listener runs after the money-refund transaction commits, in its own transaction.
            Runnable run = () -> {
                try { listener.onRefundStatusChanged(refund, success); }
                catch (Exception ex) {
                    org.slf4j.LoggerFactory.getLogger(OrderService.class)
                            .error("Refund status listener failed for {}", refundNo, ex);
                }
            };
            if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
                org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                        new org.springframework.transaction.support.TransactionSynchronization() {
                            @Override public void afterCommit() { run.run(); }
                        });
            } else {
                run.run();
            }
        }
        return refund;
    }

    private void finishRefund(Long tenantId, Order order, OrderRefund refund) {
        long refunded = (order.getRefundedAmountCent() == null ? 0 : order.getRefundedAmountCent())
                + refund.getAmountCent();
        order.setRefundedAmountCent(refunded);
        boolean full = refunded >= order.getPayAmountCent();
        if (refund.isCompensation()) {
            order.setPaymentReconciledAt(Instant.now());
        } else if (full && !"REFUNDED".equals(order.getStatus())) {
            if (shouldRestoreStock(order, refund)) {
                restoreInventory(tenantId, order);
            }
            Member member = lockMember(tenantId, order.getMemberId());
            member.setTotalSpentCent(Math.max(0, member.getTotalSpentCent() - order.getPayAmountCent()));
            member.setOrderCount(Math.max(0, member.getOrderCount() - 1));
            long earned = pointsLedger.findByTenantIdAndMemberIdAndRefId(
                            tenantId, order.getMemberId(), order.getOrderNo()).stream()
                    .mapToLong(PointsLedgerEntry::getChangeAmount)
                    .filter(value -> value > 0)
                    .sum();
            long pointsAvailable = Math.max(0L, member.getPoints());
            long pointsToDeduct = Math.min(pointsAvailable, earned);
            if (pointsToDeduct > 0) {
                member.setPoints(pointsAvailable - pointsToDeduct);
                PointsLedgerEntry entry = new PointsLedgerEntry();
                entry.setTenantId(tenantId);
                entry.setMemberId(member.getId());
                entry.setChangeAmount(-pointsToDeduct);
                entry.setReason(pointsToDeduct < earned
                        ? "全额退款扣回剩余可用订单积分（已使用积分不追成负数）" : "全额退款扣回订单积分");
                entry.setRefId(order.getOrderNo());
                pointsLedger.save(entry);
            }
            members.save(member);
            if (order.getCouponId() != null && shouldReturnCoupon(order, refund)) {
                coupons.restoreAfterRefund(tenantId, order.getCouponId(), order.getId());
            }
            order.setStatus(OrderStatus.valueOf(order).requireNext(OrderStatus.REFUNDED).name());
            promotions.release(tenantId, order.getMarketingType(), order.getMarketingActivityId(),
                    order.getMemberId(), order.getId(), totalQuantity(order));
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

    private boolean shouldRestoreStock(Order order, OrderRefund refund) {
        if (Boolean.TRUE.equals(refund.getRestoreStock())) return true;
        if (Boolean.FALSE.equals(refund.getRestoreStock())) return false;
        // Automatic default (caller did not choose): restore only an unshipped order
        // refunded in full in a single shot.
        return "PAID".equals(order.getStatus())
                && order.getRefundedAmountCent() - refund.getAmountCent() <= 0;
    }

    private boolean shouldReturnCoupon(Order order, OrderRefund refund) {
        if (Boolean.TRUE.equals(refund.getRestoreStock())) return true;
        boolean noPriorRefund = order.getRefundedAmountCent() != null
                && order.getRefundedAmountCent() - refund.getAmountCent() <= 0;
        return noPriorRefund && "PAID".equals(order.getStatus());
    }

    private void restoreInventory(Long tenantId, Order order) {
        for (OrderItem item : items.findByOrderId(order.getId())) {
            Product product = products.findByIdAndTenantIdForUpdate(item.getProductId(), tenantId).orElse(null);
            if (product == null) continue;
            product.setSales(Math.max(0, product.getSales() - item.getQuantity()));
            products.save(product);
            if (item.getSkuId() != null) {
                ProductSku sku = skus.findForUpdate(item.getSkuId(), tenantId, item.getProductId()).orElse(null);
                if (sku != null) {
                    sku.setSales(Math.max(0, sku.getSales() - item.getQuantity()));
                    skus.save(sku);
                }
            }
        }
        inventory.restore(tenantId, order);
    }

    private ProductSku resolveSku(Long tenantId, Product product, Long skuId, boolean forUpdate) {
        ProductSku sku;
        if (skuId == null) {
            sku = skus.findFirstByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(tenantId, product.getId())
                    .orElse(null);
            if (sku == null) {
                return forUpdate ? createDefaultSku(product) : virtualDefaultSku(product);
            }
            if (forUpdate) {
                sku = skus.findForUpdate(sku.getId(), tenantId, product.getId()).orElse(sku);
            }
        } else {
            sku = (forUpdate ? skus.findForUpdate(skuId, tenantId, product.getId())
                    : skus.findByIdAndTenantIdAndProductId(skuId, tenantId, product.getId()))
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "SKU_INVALID", "商品规格不存在"));
        }
        if (!Boolean.TRUE.equals(sku.getEnabled())) {
            throw new ApiException(HttpStatus.CONFLICT, "SKU_DISABLED", "商品规格已停用");
        }
        return sku;
    }

    private ProductSku virtualDefaultSku(Product product) {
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

    private int totalQuantity(Order order) {
        return items.findByOrderId(order.getId()).stream().mapToInt(OrderItem::getQuantity).sum();
    }

    private void closePaymentAfterCommit(Long tenantId, Order order) {
        Runnable close = () -> paymentClosePorts.forEach(port -> {
            try { port.close(tenantId, order); }
            catch (Exception ignored) { /* The payment reconciliation worker retries closure. */ }
        });
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            close.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { close.run(); }
        });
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
        if (trimmed.length() > 96) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY", "幂等键过长");
        }
        return trimmed;
    }

    private String trim(String value, int max) {
        return value == null ? "" : value.trim().substring(0, Math.min(max, value.trim().length()));
    }

    private record PricedLine(OrderItem item, String imageUrl, long originalUnitPriceCent) { }

    private record CheckoutPricing(List<PricedLine> lines, long goodsAmountCent, long priceDiscountCent,
                                   long couponAmountCent, long fullReductionDiscountCent,
                                   long memberDiscountCent, long shippingFeeCent, long payAmountCent,
                                   FulfillmentPort.FulfillmentInfo fulfillmentInfo, Coupon coupon,
                                   PromotionService.PromotionQuote promotionQuote,
                                   PromotionService.FullReductionResult fullReduction,
                                   MemberLevelService.CheckoutBenefits memberBenefits,
                                   ShippingDtos.Quote shippingQuote) { }

}
