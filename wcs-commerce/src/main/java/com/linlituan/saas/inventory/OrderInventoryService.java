package com.linlituan.saas.inventory;

import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderItem;
import com.linlituan.saas.order.OrderItemRepository;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.product.ProductSkuRepository;
import com.linlituan.saas.product.ProductSku;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

@Service
public class OrderInventoryService {
    private final OrderInventoryReservationRepository reservations;
    private final OrderItemRepository items;
    private final ProductRepository products;
    private final ProductSkuRepository skus;
    private final WarehouseInventoryService warehouses;

    public OrderInventoryService(OrderInventoryReservationRepository reservations, OrderItemRepository items,
                                 ProductRepository products, ProductSkuRepository skus, WarehouseInventoryService warehouses) {
        this.reservations = reservations; this.items = items; this.products = products;
        this.skus = skus; this.warehouses = warehouses;
    }

    public void reserve(Order order, List<OrderItem> lines) {
        if (order.getWarehouseId() == null) {
            throw new IllegalStateException("订单必须绑定有效仓库后才能锁定库存");
        }
        List<OrderItem> orderedLines = lines.stream()
                .sorted(Comparator.comparing(OrderItem::getProductId).thenComparing(OrderItem::getSkuId))
                .toList();
        for (OrderItem line : orderedLines) {
            ProductSku sku = skus.findForUpdate(line.getSkuId(), order.getTenantId(), line.getProductId()).orElseThrow();
            WarehouseStock stock = warehouses.change(order.getTenantId(), order.getWarehouseId(), sku, 0,
                    line.getQuantity(), "RESERVE", order.getOrderNo(), "下单锁定仓库库存");
            OrderInventoryReservation reservation = new OrderInventoryReservation();
            reservation.setTenantId(order.getTenantId()); reservation.setOrderId(order.getId());
            reservation.setOrderItemId(line.getId()); reservation.setWarehouseId(order.getWarehouseId());
            reservation.setWarehouseStockId(stock.getId()); reservation.setSkuId(line.getSkuId());
            reservation.setProductId(line.getProductId()); reservation.setQuantity(line.getQuantity());
            reservation.setStatus("RESERVED"); reservations.save(reservation);
        }
    }

    public void confirmPaid(Order order) {
        for (OrderInventoryReservation reservation : reservations.findForUpdate(order.getTenantId(), order.getId())) {
            if (!"RESERVED".equals(reservation.getStatus())) continue;
            ProductSku sku = skus.findForUpdate(reservation.getSkuId(), order.getTenantId(), reservation.getProductId()).orElseThrow();
            warehouses.change(order.getTenantId(), reservation.getWarehouseId(), sku, -reservation.getQuantity(),
                    -reservation.getQuantity(), "PAY", order.getOrderNo(), "支付后锁定库存转实扣");
            reservation.setStatus("PAID"); reservation.setPaidAt(Instant.now()); reservations.save(reservation);
        }
    }

    /**
     * Restores stock for specific order items (e.g. a returned item in an after-sale) and marks
     * their reservations RESTORED so a later full refund never restores the same units twice.
     * Returns the number of units actually restored.
     */
    public int restoreForItems(Long tenantId, Order order, java.util.Collection<Long> orderItemIds) {
        if (orderItemIds == null || orderItemIds.isEmpty()) return 0;
        List<OrderInventoryReservation> all = reservations.findForUpdate(tenantId, order.getId());
        java.util.Set<Long> target = new java.util.HashSet<>(orderItemIds);
        int restoredUnits = 0;
        java.util.Set<Long> productsTouched = new java.util.HashSet<>();
        for (OrderInventoryReservation reservation : all) {
            if (!target.contains(reservation.getOrderItemId())) continue;
            if ("RESTORED".equals(reservation.getStatus())) continue;
            boolean reserved = "RESERVED".equals(reservation.getStatus());
            ProductSku sku = skus.findForUpdate(reservation.getSkuId(), tenantId, reservation.getProductId()).orElseThrow();
            warehouses.change(tenantId, reservation.getWarehouseId(), sku, reserved ? 0 : reservation.getQuantity(),
                    reserved ? -reservation.getQuantity() : 0, "RESTORE", order.getOrderNo(), "售后退货入库回补库存");
            reservation.setStatus("RESTORED"); reservation.setRestoredAt(Instant.now()); reservations.save(reservation);
            restoredUnits += reservation.getQuantity();
            productsTouched.add(reservation.getProductId());
        }
        return restoredUnits;
    }

    public boolean hasUnrestoredReservations(Long tenantId, Order order) {
        return reservations.findForUpdate(tenantId, order.getId()).stream()
                .anyMatch(r -> !"RESTORED".equals(r.getStatus()));
    }

    /**
     * Distinguishes a warehouse-tracked order from legacy orders created before reservations existed.
     * A zero restore count is not enough: the rows may already be RESTORED, and treating that as a
     * legacy order would add the same units a second time.
     */
    public boolean hasReservations(Long tenantId, Long orderId) {
        return reservations.existsByTenantIdAndOrderId(tenantId, orderId);
    }

    public void restore(Long tenantId, Order order) {
        List<OrderInventoryReservation> locked = reservations.findForUpdate(tenantId, order.getId());
        for (OrderInventoryReservation reservation : locked) {
            if ("RESTORED".equals(reservation.getStatus())) continue;
            boolean reserved = "RESERVED".equals(reservation.getStatus());
            ProductSku sku = skus.findForUpdate(reservation.getSkuId(), tenantId, reservation.getProductId()).orElseThrow();
            warehouses.change(tenantId, reservation.getWarehouseId(), sku, reserved ? 0 : reservation.getQuantity(),
                    reserved ? -reservation.getQuantity() : 0, "RESTORE", order.getOrderNo(), "取消或全额退款回补库存");
            reservation.setStatus("RESTORED"); reservation.setRestoredAt(Instant.now()); reservations.save(reservation);
        }
        if (!locked.isEmpty()) return;
        // Orders created before warehouse tracking retain the legacy restore path.
        for (OrderItem item : items.findByOrderId(order.getId())) {
            Product product = products.findByIdAndTenantIdForUpdate(item.getProductId(), tenantId).orElse(null);
            if (product == null) continue;
            product.setStock(product.getStock() + item.getQuantity()); products.save(product);
            if (item.getSkuId() != null) skus.findForUpdate(item.getSkuId(), tenantId, item.getProductId()).ifPresent(sku -> {
                sku.setStock(sku.getStock() + item.getQuantity()); skus.save(sku);
            });
        }
    }
}
