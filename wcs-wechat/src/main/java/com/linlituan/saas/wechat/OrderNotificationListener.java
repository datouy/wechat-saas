package com.linlituan.saas.wechat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderLifecycleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;

@Component
public class OrderNotificationListener implements OrderLifecycleListener {
    private final TenantWechatConfigService configs;
    private final NotificationOutboxRepository outbox;
    private final ObjectMapper objectMapper;
    private final NotificationCenterService notifications;
    private final TransactionTemplate transactions;

    public OrderNotificationListener(TenantWechatConfigService configs, NotificationOutboxRepository outbox,
                                     ObjectMapper objectMapper, NotificationCenterService notifications,
                                     PlatformTransactionManager transactionManager) {
        this.configs = configs;
        this.outbox = outbox;
        this.objectMapper = objectMapper;
        this.notifications = notifications;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void onPaid(Order order) {
        enqueue(order, "orderPaid", "订单已支付", Map.of(
                "character_string1", Map.of("value", order.getOrderNo()),
                "amount2", Map.of("value", String.format("%.2f", order.getPayAmountCent() / 100.0))));
    }

    @Override
    public void onRefunded(Order order, long refundAmountCent, boolean fullRefund) {
        enqueue(order, "orderRefunded", "订单已退款", Map.of(
                "character_string1", Map.of("value", order.getOrderNo()),
                "amount2", Map.of("value", String.format("%.2f", refundAmountCent / 100.0))));
    }

    private void enqueue(Order order, String event, String title, Map<String, Object> data) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    persistSafely(order, event, title, data);
                }
            });
            return;
        }
        persistSafely(order, event, title, data);
    }

    private void persistSafely(Order order, String event, String title, Map<String, Object> data) {
        try {
            transactions.executeWithoutResult(status -> {
                notifications.send(new com.linlituan.saas.common.NotificationRequested(
                        order.getTenantId(), order.getMemberId(), event, title,
                        event.equals("orderPaid") ? "订单 " + order.getOrderNo() + " 已支付"
                                : "订单 " + order.getOrderNo() + " 已退款",
                        "pages/orders/orders", java.util.List.of("IN_APP")));
                enqueueWechat(order, event, title, data);
            });
        } catch (Exception ignored) {
            // Notification persistence must not roll back the order transition.
        }
    }

    private void enqueueWechat(Order order, String event, String title, Map<String, Object> data) {
        Map<String, Map<String, Object>> templates = templates(order.getTenantId());
        Map<String, Object> config = templates.get(event);
        if (config == null) return;
        String templateId = String.valueOf(config.getOrDefault("templateId", ""));
        if (templateId.isBlank()) return;
        NotificationOutbox item = new NotificationOutbox();
        item.setTenantId(order.getTenantId());
        item.setMemberId(order.getMemberId());
        item.setEvent(event);
        item.setTitle(title);
        item.setTemplateId(templateId);
        item.setPage(String.valueOf(config.getOrDefault("page", "pages/orders/orders")));
        item.setPayloadJson(write(data));
        item.setStatus("QUEUED");
        outbox.save(item);
    }

    private Map<String, Map<String, Object>> templates(Long tenantId) {
        try {
            return objectMapper.readValue(configs.runtime(tenantId).subscribeTemplatesJson(), new TypeReference<>() {});
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }
}
