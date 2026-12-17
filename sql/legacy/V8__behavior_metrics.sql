CREATE TABLE saas_product_behavior_events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NULL,
  product_id BIGINT NOT NULL,
  sku_id BIGINT NULL,
  event_type VARCHAR(24) NOT NULL,
  quantity INT NOT NULL DEFAULT 1,
  order_id BIGINT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_behavior_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_behavior_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT fk_behavior_product FOREIGN KEY (product_id) REFERENCES saas_products(id)
);

CREATE TABLE saas_product_metrics_daily (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  metric_date DATE NOT NULL,
  views BIGINT NOT NULL DEFAULT 0,
  cart_adds BIGINT NOT NULL DEFAULT 0,
  purchases BIGINT NOT NULL DEFAULT 0,
  repurchases BIGINT NOT NULL DEFAULT 0,
  revenue_cent BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_metric_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_metric_product FOREIGN KEY (product_id) REFERENCES saas_products(id),
  CONSTRAINT uk_metric_product_date UNIQUE (tenant_id, product_id, metric_date)
);

CREATE INDEX idx_behavior_tenant_event_date ON saas_product_behavior_events (tenant_id, event_type, created_at);
CREATE INDEX idx_behavior_tenant_member_date ON saas_product_behavior_events (tenant_id, member_id, created_at);
CREATE INDEX idx_behavior_tenant_product_date ON saas_product_behavior_events (tenant_id, product_id, created_at);
CREATE INDEX idx_metrics_tenant_date ON saas_product_metrics_daily (tenant_id, metric_date, product_id);
