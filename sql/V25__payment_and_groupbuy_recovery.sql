ALTER TABLE saas_orders ADD COLUMN late_payment_at TIMESTAMP NULL;
ALTER TABLE saas_orders ADD COLUMN payment_reconciled_at TIMESTAMP NULL;
ALTER TABLE saas_order_refunds ADD COLUMN compensation BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX idx_orders_cancelled_payment_reconcile
  ON saas_orders (payment_mode, status, cancelled_at, payment_reconciled_at);
CREATE INDEX idx_orders_late_payment_reconcile
  ON saas_orders (payment_mode, late_payment_at, payment_reconciled_at);

CREATE TABLE saas_group_buy_refund_tasks (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  session_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL,
  attempts INT NOT NULL DEFAULT 0,
  next_attempt_at TIMESTAMP NOT NULL,
  last_error VARCHAR(500) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_group_refund_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_group_refund_session FOREIGN KEY (session_id) REFERENCES saas_group_buy_sessions(id),
  CONSTRAINT fk_group_refund_order FOREIGN KEY (order_id) REFERENCES saas_orders(id),
  CONSTRAINT uk_group_refund_order UNIQUE (tenant_id, order_id)
);
CREATE INDEX idx_group_refund_due ON saas_group_buy_refund_tasks (status, next_attempt_at, created_at);
