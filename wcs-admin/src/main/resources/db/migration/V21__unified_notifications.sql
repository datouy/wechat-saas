CREATE TABLE saas_unified_notifications (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  event_code VARCHAR(40) NOT NULL,
  title VARCHAR(120) NOT NULL,
  content VARCHAR(1000) NOT NULL,
  page_path VARCHAR(200),
  status VARCHAR(24) NOT NULL DEFAULT 'UNREAD',
  read_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_unified_notification_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_unified_notification_member FOREIGN KEY (member_id) REFERENCES saas_members(id)
);

CREATE TABLE saas_notification_deliveries (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  notification_id BIGINT NOT NULL,
  channel VARCHAR(24) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  attempts INT NOT NULL DEFAULT 0,
  payload_json TEXT,
  provider_message_id VARCHAR(120),
  error_message VARCHAR(500),
  sent_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_notification_delivery_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_notification_delivery_notification FOREIGN KEY (notification_id) REFERENCES saas_unified_notifications(id),
  CONSTRAINT uk_notification_delivery_channel UNIQUE (notification_id, channel)
);

CREATE INDEX idx_notifications_member_time ON saas_unified_notifications (tenant_id, member_id, created_at);
CREATE INDEX idx_notification_delivery_queue ON saas_notification_deliveries (status, created_at);
