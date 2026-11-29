ALTER TABLE saas_orders ADD COLUMN shipping_fee_cent BIGINT NOT NULL DEFAULT 0;
ALTER TABLE saas_orders ADD COLUMN shipping_template_id BIGINT NULL;
ALTER TABLE saas_orders ADD COLUMN pickup_code VARCHAR(32);
ALTER TABLE saas_orders ADD COLUMN pickup_verified_at TIMESTAMP NULL;
ALTER TABLE saas_orders ADD COLUMN pickup_verified_by BIGINT NULL;

CREATE TABLE saas_shipping_templates (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  name VARCHAR(80) NOT NULL,
  default_fee_cent BIGINT NOT NULL DEFAULT 0,
  free_threshold_cent BIGINT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  is_default BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_shipping_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE TABLE saas_shipping_zones (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  template_id BIGINT NOT NULL,
  province_pattern VARCHAR(80),
  city_pattern VARCHAR(80),
  fee_cent BIGINT NOT NULL DEFAULT 0,
  free_threshold_cent BIGINT NULL,
  CONSTRAINT fk_shipping_zone_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_shipping_zone_template FOREIGN KEY (template_id) REFERENCES saas_shipping_templates(id)
);

CREATE TABLE saas_logistics_tracks (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  company VARCHAR(50),
  tracking_no VARCHAR(64),
  node_time TIMESTAMP NOT NULL,
  description VARCHAR(300) NOT NULL,
  status VARCHAR(24),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_logistics_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_logistics_order FOREIGN KEY (order_id) REFERENCES saas_orders(id)
);

CREATE TABLE saas_product_favorites (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_favorite_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_favorite_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT fk_favorite_product FOREIGN KEY (product_id) REFERENCES saas_products(id),
  CONSTRAINT uk_favorite_member_product UNIQUE (tenant_id, member_id, product_id)
);

CREATE TABLE saas_product_reviews (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  order_item_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  sku_id BIGINT NULL,
  rating INT NOT NULL,
  content VARCHAR(1000) NOT NULL,
  images_json TEXT,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  merchant_reply VARCHAR(500),
  replied_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_review_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_review_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT fk_review_order FOREIGN KEY (order_id) REFERENCES saas_orders(id),
  CONSTRAINT fk_review_item FOREIGN KEY (order_item_id) REFERENCES saas_order_items(id),
  CONSTRAINT fk_review_product FOREIGN KEY (product_id) REFERENCES saas_products(id),
  CONSTRAINT uk_review_order_item UNIQUE (order_item_id)
);

CREATE TABLE saas_order_invoices (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  invoice_type VARCHAR(24) NOT NULL DEFAULT 'PERSONAL',
  title VARCHAR(120) NOT NULL,
  tax_no VARCHAR(64),
  email VARCHAR(120),
  status VARCHAR(24) NOT NULL DEFAULT 'REQUESTED',
  invoice_no VARCHAR(64),
  download_url VARCHAR(500),
  issued_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_invoice_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_invoice_order FOREIGN KEY (order_id) REFERENCES saas_orders(id),
  CONSTRAINT fk_invoice_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT uk_invoice_order UNIQUE (order_id)
);

ALTER TABLE saas_after_sales ADD COLUMN sla_deadline TIMESTAMP NULL;
ALTER TABLE saas_after_sales ADD COLUMN return_company VARCHAR(50);
ALTER TABLE saas_after_sales ADD COLUMN return_tracking_no VARCHAR(64);
ALTER TABLE saas_after_sales ADD COLUMN returned_at TIMESTAMP NULL;
ALTER TABLE saas_after_sales ADD COLUMN received_at TIMESTAMP NULL;
ALTER TABLE saas_after_sales ADD COLUMN received_by BIGINT NULL;
ALTER TABLE saas_after_sales ADD COLUMN sla_breached BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_shipping_tenant_default ON saas_shipping_templates (tenant_id, enabled, is_default);
CREATE INDEX idx_logistics_tenant_order_time ON saas_logistics_tracks (tenant_id, order_id, node_time);
CREATE INDEX idx_reviews_tenant_product ON saas_product_reviews (tenant_id, product_id, status, created_at);
CREATE INDEX idx_favorites_tenant_member ON saas_product_favorites (tenant_id, member_id, created_at);
CREATE INDEX idx_invoices_tenant_status ON saas_order_invoices (tenant_id, status, created_at);
