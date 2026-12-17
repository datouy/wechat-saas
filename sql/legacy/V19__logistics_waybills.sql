CREATE TABLE saas_waybills (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  provider VARCHAR(40) NOT NULL,
  company VARCHAR(50) NOT NULL,
  waybill_no VARCHAR(96) NOT NULL,
  status VARCHAR(24) NOT NULL,
  request_json TEXT,
  response_json TEXT,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_waybill_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_waybill_order FOREIGN KEY (order_id) REFERENCES saas_orders(id),
  CONSTRAINT uk_waybill_order UNIQUE (tenant_id, order_id)
);

CREATE UNIQUE INDEX uk_orders_tenant_pickup_code ON saas_orders (tenant_id, pickup_code);
CREATE INDEX idx_logistics_tracking_lookup ON saas_logistics_tracks (tenant_id, order_id, tracking_no);
