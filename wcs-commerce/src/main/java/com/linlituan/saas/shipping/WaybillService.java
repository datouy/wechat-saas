package com.linlituan.saas.shipping;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderDtos;
import com.linlituan.saas.order.OrderItemRepository;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WaybillService {
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final WaybillRepository waybills;
    private final LogisticsProviderPort provider;
    private final OrderService orderService;
    private final ObjectMapper objectMapper;

    public WaybillService(OrderRepository orders, OrderItemRepository orderItems, WaybillRepository waybills,
                          LogisticsProviderPort provider, OrderService orderService, ObjectMapper objectMapper) {
        this.orders = orders;
        this.orderItems = orderItems;
        this.waybills = waybills;
        this.provider = provider;
        this.orderService = orderService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ShippingDtos.WaybillView create(Long tenantId, Long orderId, ShippingDtos.WaybillRequest request) {
        if (request == null || request.company() == null || request.company().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WAYBILL_COMPANY", "请选择物流公司编码");
        }
        Order order = orders.findByIdAndTenantId(orderId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (!"PAID".equals(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_STATE", "仅待发货订单可以生成电子面单");
        }
        Waybill existing = waybills.findByTenantIdAndOrderId(tenantId, orderId).orElse(null);
        if (existing != null) return view(existing);
        String goods = orderItems.findByOrderId(orderId).stream()
                .map(item -> item.getProductName()).findFirst().orElse("社区商品");
        LogisticsProviderPort.WaybillRequest providerRequest = new LogisticsProviderPort.WaybillRequest(
                request.company(), request.prefillTrackingNo(), null, null, null,
                order.getReceiverName(), order.getReceiverPhone(), order.getDeliveryAddress(), goods, 1,
                order.getRemark());
        LogisticsProviderPort.WaybillResult result = provider.createWaybill(providerRequest);
        if (result.waybillNo() == null || result.waybillNo().isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "WAYBILL_FAILED", "物流服务商未返回运单号");
        }
        Waybill row = new Waybill();
        row.setTenantId(tenantId);
        row.setOrderId(orderId);
        row.setProvider(result.provider());
        row.setCompany(result.company());
        row.setWaybillNo(result.waybillNo());
        row.setStatus("CREATED");
        row.setRequestJson(write(providerRequest));
        row.setResponseJson(result.responseJson());
        waybills.save(row);
        orderService.deliver(tenantId, orderId, new OrderDtos.DeliverRequest(
                result.company(), result.waybillNo()));
        return view(row);
    }

    private ShippingDtos.WaybillView view(Waybill row) {
        return new ShippingDtos.WaybillView(row.getId(), row.getOrderId(), row.getProvider(),
                row.getCompany(), row.getWaybillNo(), row.getStatus(), row.getCreatedAt());
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }
}
