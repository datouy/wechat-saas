package com.linlituan.saas.wechat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {
    List<NotificationDelivery> findTop100ByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<NotificationDelivery> findTop50ByStatusOrderByCreatedAtAsc(String status);
    List<NotificationDelivery> findByNotificationIdOrderByCreatedAtAsc(Long notificationId);
}
