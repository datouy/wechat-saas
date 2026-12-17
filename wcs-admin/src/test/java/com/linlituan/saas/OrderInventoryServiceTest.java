package com.linlituan.saas;

import com.linlituan.saas.inventory.OrderInventoryReservation;
import com.linlituan.saas.inventory.OrderInventoryReservationRepository;
import com.linlituan.saas.inventory.OrderInventoryService;
import com.linlituan.saas.inventory.WarehouseInventoryService;
import com.linlituan.saas.inventory.WarehouseStock;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderItem;
import com.linlituan.saas.order.OrderItemRepository;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.product.ProductSku;
import com.linlituan.saas.product.ProductSkuRepository;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderInventoryServiceTest {
    @Test
    void reservationLocksProductsAndSkusInStableOrder() {
        OrderInventoryReservationRepository reservations = mock(OrderInventoryReservationRepository.class);
        OrderItemRepository items = mock(OrderItemRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        ProductSkuRepository skus = mock(ProductSkuRepository.class);
        WarehouseInventoryService warehouses = mock(WarehouseInventoryService.class);
        OrderInventoryService service = new OrderInventoryService(reservations, items, products, skus, warehouses);
        Order order = new Order();
        order.setId(10L);
        order.setTenantId(1L);
        order.setOrderNo("ORDER-1");
        order.setWarehouseId(5L);
        OrderItem high = item(2L, 20L);
        OrderItem low = item(1L, 10L);
        ProductSku skuLow = sku(1L, 10L);
        ProductSku skuHigh = sku(2L, 20L);
        WarehouseStock stock = new WarehouseStock();
        stock.setId(30L);
        when(skus.findForUpdate(1L, 1L, 10L)).thenReturn(Optional.of(skuLow));
        when(skus.findForUpdate(2L, 1L, 20L)).thenReturn(Optional.of(skuHigh));
        when(warehouses.change(anyLong(), anyLong(), any(ProductSku.class), anyInt(), anyInt(),
                anyString(), anyString(), anyString())).thenReturn(stock);
        when(reservations.save(any(OrderInventoryReservation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.reserve(order, List.of(high, low));

        InOrder locks = inOrder(skus);
        locks.verify(skus).findForUpdate(1L, 1L, 10L);
        locks.verify(skus).findForUpdate(2L, 1L, 20L);
        verify(reservations, times(2)).save(any(OrderInventoryReservation.class));
    }

    private OrderItem item(Long skuId, Long productId) {
        OrderItem item = new OrderItem();
        item.setSkuId(skuId);
        item.setProductId(productId);
        item.setQuantity(1);
        return item;
    }

    private ProductSku sku(Long id, Long productId) {
        ProductSku sku = new ProductSku();
        sku.setId(id);
        sku.setProductId(productId);
        sku.setSpecName("规格" + id);
        return sku;
    }
}
