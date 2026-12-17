ALTER TABLE saas_order_refunds ADD COLUMN error_message VARCHAR(500) NULL;
ALTER TABLE saas_order_refunds ADD COLUMN requested_amount_cent BIGINT NULL;
ALTER TABLE saas_order_refunds ADD COLUMN submitting_at TIMESTAMP NULL;
ALTER TABLE saas_seckill_order_requests ADD COLUMN redis_restored BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE saas_seckill_order_requests ADD COLUMN processing_started_at TIMESTAMP NULL;
ALTER TABLE saas_seckill_order_requests ADD COLUMN attempts INT NOT NULL DEFAULT 0;
ALTER TABLE saas_marketing_campaigns ADD COLUMN last_member_id BIGINT NOT NULL DEFAULT 0;
DELETE FROM saas_marketing_messages WHERE id NOT IN (
  SELECT id FROM (SELECT MIN(id) AS id FROM saas_marketing_messages GROUP BY campaign_id, member_id) retained
);
ALTER TABLE saas_marketing_messages ADD CONSTRAINT uk_marketing_message_recipient UNIQUE (campaign_id, member_id);
ALTER TABLE saas_notification_deliveries ADD COLUMN next_attempt_at TIMESTAMP NULL;
ALTER TABLE saas_notification_deliveries ADD COLUMN claim_owner VARCHAR(64) NULL;
ALTER TABLE saas_notification_deliveries ADD COLUMN claimed_at TIMESTAMP NULL;
ALTER TABLE saas_notification_outbox ADD COLUMN claim_owner VARCHAR(64) NULL;
ALTER TABLE saas_notification_outbox ADD COLUMN claimed_at TIMESTAMP NULL;
ALTER TABLE saas_notification_deliveries ADD COLUMN idempotency_key VARCHAR(120) NULL;
ALTER TABLE saas_notification_outbox ADD COLUMN idempotency_key VARCHAR(120) NULL;
UPDATE saas_notification_deliveries SET idempotency_key = CONCAT('notification-', notification_id, '-', channel)
WHERE idempotency_key IS NULL;
UPDATE saas_notification_outbox SET idempotency_key = CONCAT('outbox-', id) WHERE idempotency_key IS NULL;
CREATE INDEX idx_notification_delivery_retry ON saas_notification_deliveries (status, next_attempt_at, created_at);
CREATE INDEX idx_notification_outbox_retry ON saas_notification_outbox (status, next_attempt_at, created_at);

CREATE TABLE saas_order_inventory_reservations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  order_item_id BIGINT NOT NULL,
  warehouse_id BIGINT NOT NULL,
  warehouse_stock_id BIGINT NOT NULL,
  sku_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  status VARCHAR(24) NOT NULL,
  paid_at TIMESTAMP NULL,
  restored_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_order_inventory_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_order_inventory_order FOREIGN KEY (order_id) REFERENCES saas_orders(id),
  CONSTRAINT fk_order_inventory_item FOREIGN KEY (order_item_id) REFERENCES saas_order_items(id),
  CONSTRAINT fk_order_inventory_warehouse FOREIGN KEY (warehouse_id) REFERENCES saas_warehouses(id),
  CONSTRAINT fk_order_inventory_stock FOREIGN KEY (warehouse_stock_id) REFERENCES saas_warehouse_stocks(id),
  CONSTRAINT uk_order_inventory_item UNIQUE (order_item_id),
  CONSTRAINT ck_order_inventory_quantity CHECK (quantity > 0),
  CONSTRAINT ck_order_inventory_status CHECK (status IN ('RESERVED', 'PAID', 'RESTORED'))
);

CREATE INDEX idx_order_inventory_order ON saas_order_inventory_reservations (tenant_id, order_id, status);
CREATE INDEX idx_order_inventory_stock ON saas_order_inventory_reservations (warehouse_stock_id, status);
CREATE UNIQUE INDEX uk_seckill_request_order ON saas_seckill_order_requests (tenant_id, order_id);

CREATE TABLE saas_inventory_ledgers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  warehouse_id BIGINT NOT NULL,
  warehouse_stock_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  sku_id BIGINT NOT NULL,
  operation VARCHAR(24) NOT NULL,
  reference_no VARCHAR(80),
  quantity INT NOT NULL,
  before_stock INT NOT NULL,
  after_stock INT NOT NULL,
  before_locked_stock INT NOT NULL,
  after_locked_stock INT NOT NULL,
  reason VARCHAR(200),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_inventory_ledger_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_inventory_ledger_stock FOREIGN KEY (warehouse_stock_id) REFERENCES saas_warehouse_stocks(id)
);
CREATE INDEX idx_inventory_ledger_sku ON saas_inventory_ledgers (tenant_id, sku_id, id);
