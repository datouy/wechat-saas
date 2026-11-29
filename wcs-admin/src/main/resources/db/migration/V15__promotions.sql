CREATE TABLE saas_marketing_activities (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  activity_type VARCHAR(24) NOT NULL,
  title VARCHAR(100) NOT NULL,
  product_id BIGINT NOT NULL,
  sku_id BIGINT NOT NULL,
  price_cent BIGINT NOT NULL,
  stock INT NOT NULL DEFAULT 0,
  used_stock INT NOT NULL DEFAULT 0,
  per_member INT NOT NULL DEFAULT 1,
  start_at TIMESTAMP NOT NULL,
  end_at TIMESTAMP NOT NULL,
  cost_cent BIGINT NOT NULL DEFAULT 0,
  config_json TEXT,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_marketing_activity_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_marketing_activity_product FOREIGN KEY (product_id) REFERENCES saas_products(id),
  CONSTRAINT fk_marketing_activity_sku FOREIGN KEY (sku_id) REFERENCES saas_product_skus(id)
);

CREATE TABLE saas_full_reduction_rules (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  title VARCHAR(100) NOT NULL,
  threshold_cent BIGINT NOT NULL,
  discount_cent BIGINT NOT NULL,
  start_at TIMESTAMP NOT NULL,
  end_at TIMESTAMP NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_full_reduction_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE TABLE saas_bargain_participations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  activity_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  current_price_cent BIGINT NOT NULL,
  helper_count INT NOT NULL DEFAULT 0,
  status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_bargain_participation_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_bargain_participation_activity FOREIGN KEY (activity_id) REFERENCES saas_marketing_activities(id),
  CONSTRAINT fk_bargain_participation_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT uk_bargain_member_activity UNIQUE (tenant_id, activity_id, member_id)
);

CREATE TABLE saas_bargain_helpers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  participation_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  discount_cent BIGINT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_bargain_helper_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_bargain_helper_participation FOREIGN KEY (participation_id) REFERENCES saas_bargain_participations(id),
  CONSTRAINT fk_bargain_helper_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT uk_bargain_helper UNIQUE (participation_id, member_id)
);

ALTER TABLE saas_orders ADD COLUMN marketing_type VARCHAR(24) NULL;
ALTER TABLE saas_orders ADD COLUMN marketing_activity_id BIGINT NULL;
ALTER TABLE saas_orders ADD COLUMN marketing_discount_cent BIGINT NOT NULL DEFAULT 0;

CREATE INDEX idx_marketing_activities_active ON saas_marketing_activities (tenant_id, enabled, activity_type, start_at, end_at);
CREATE INDEX idx_full_reduction_active ON saas_full_reduction_rules (tenant_id, enabled, start_at, end_at);
