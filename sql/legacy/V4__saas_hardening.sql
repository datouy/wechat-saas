ALTER TABLE saas_tenants ADD COLUMN expires_at TIMESTAMP NULL;

CREATE TABLE saas_tenant_wechat_configs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  app_id VARCHAR(64),
  app_secret_cipher VARCHAR(1024),
  mch_id VARCHAR(64),
  api_v3_key_cipher VARCHAR(1024),
  private_key_cipher TEXT,
  serial_no VARCHAR(128),
  public_key_cipher TEXT,
  public_key_id VARCHAR(128),
  notify_url VARCHAR(300),
  subscribe_templates_json TEXT,
  mock BOOLEAN NOT NULL DEFAULT TRUE,
  payment_enabled BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_tenant_wechat_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_tenant_wechat_tenant UNIQUE (tenant_id)
);

ALTER TABLE saas_orders ADD COLUMN idempotency_key VARCHAR(96);
ALTER TABLE saas_orders ADD COLUMN coupon_id BIGINT;
ALTER TABLE saas_orders ADD COLUMN coupon_amount_cent BIGINT NOT NULL DEFAULT 0;
ALTER TABLE saas_orders ADD COLUMN group_buy_id BIGINT;
ALTER TABLE saas_orders ADD COLUMN delivery_type VARCHAR(24) NOT NULL DEFAULT 'PICKUP';
ALTER TABLE saas_orders ADD COLUMN pickup_point_id BIGINT;
ALTER TABLE saas_orders ADD COLUMN pickup_point_name VARCHAR(80);
ALTER TABLE saas_orders ADD COLUMN pickup_address VARCHAR(255);
ALTER TABLE saas_orders ADD COLUMN receiver_name VARCHAR(80);
ALTER TABLE saas_orders ADD COLUMN receiver_phone VARCHAR(32);
ALTER TABLE saas_orders ADD COLUMN delivery_address VARCHAR(255);
ALTER TABLE saas_orders ADD COLUMN leader_id BIGINT;
ALTER TABLE saas_orders ADD CONSTRAINT uk_orders_tenant_idempotency UNIQUE (tenant_id, idempotency_key);
CREATE INDEX idx_orders_tenant_member_created ON saas_orders (tenant_id, member_id, created_at);
CREATE INDEX idx_orders_tenant_pickup ON saas_orders (tenant_id, pickup_point_id, created_at);

ALTER TABLE saas_coupons ADD COLUMN used_order_id BIGINT;
CREATE INDEX idx_coupons_used_order ON saas_coupons (tenant_id, used_order_id);

ALTER TABLE saas_group_buy_participants ADD COLUMN order_id BIGINT;

CREATE TABLE saas_communities (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  name VARCHAR(80) NOT NULL,
  address VARCHAR(255) NOT NULL,
  contact_name VARCHAR(80),
  contact_phone VARCHAR(32),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_community_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE TABLE saas_pickup_points (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  community_id BIGINT NOT NULL,
  name VARCHAR(80) NOT NULL,
  address VARCHAR(255) NOT NULL,
  contact_name VARCHAR(80),
  contact_phone VARCHAR(32),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_pickup_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_pickup_community FOREIGN KEY (community_id) REFERENCES saas_communities(id)
);

CREATE TABLE saas_leaders (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  community_id BIGINT NOT NULL,
  pickup_point_id BIGINT NOT NULL,
  commission_rate_bps INT NOT NULL DEFAULT 0,
  status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_leader_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_leader_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT fk_leader_community FOREIGN KEY (community_id) REFERENCES saas_communities(id),
  CONSTRAINT fk_leader_pickup FOREIGN KEY (pickup_point_id) REFERENCES saas_pickup_points(id)
);

CREATE TABLE saas_member_addresses (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  receiver_name VARCHAR(80) NOT NULL,
  phone VARCHAR(32) NOT NULL,
  province VARCHAR(40),
  city VARCHAR(40),
  district VARCHAR(40),
  detail VARCHAR(255) NOT NULL,
  is_default BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_address_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_address_member FOREIGN KEY (member_id) REFERENCES saas_members(id)
);

CREATE TABLE saas_delivery_batches (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  pickup_point_id BIGINT NOT NULL,
  batch_date DATE NOT NULL,
  cutoff_at TIMESTAMP NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
  note VARCHAR(200),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_batch_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_batch_pickup FOREIGN KEY (pickup_point_id) REFERENCES saas_pickup_points(id)
);

CREATE TABLE saas_commissions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  order_no VARCHAR(40) NOT NULL,
  leader_id BIGINT NOT NULL,
  pickup_point_id BIGINT NOT NULL,
  amount_cent BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  settled_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_commission_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_commission_order FOREIGN KEY (order_id) REFERENCES saas_orders(id),
  CONSTRAINT fk_commission_leader FOREIGN KEY (leader_id) REFERENCES saas_leaders(id),
  CONSTRAINT fk_commission_pickup FOREIGN KEY (pickup_point_id) REFERENCES saas_pickup_points(id),
  CONSTRAINT uk_commission_order UNIQUE (tenant_id, order_id)
);

CREATE TABLE saas_cart_items (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_cart_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_cart_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT fk_cart_product FOREIGN KEY (product_id) REFERENCES saas_products(id),
  CONSTRAINT uk_cart_member_product UNIQUE (tenant_id, member_id, product_id)
);

CREATE TABLE saas_after_sales (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  request_type VARCHAR(24) NOT NULL,
  reason VARCHAR(300) NOT NULL,
  desired_amount_cent BIGINT,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  handle_note VARCHAR(500),
  handled_by BIGINT,
  handled_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_aftersales_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_aftersales_order FOREIGN KEY (order_id) REFERENCES saas_orders(id),
  CONSTRAINT fk_aftersales_member FOREIGN KEY (member_id) REFERENCES saas_members(id)
);

CREATE INDEX idx_communities_tenant ON saas_communities (tenant_id, enabled);
CREATE INDEX idx_pickup_tenant_community ON saas_pickup_points (tenant_id, community_id, enabled);
CREATE INDEX idx_leaders_tenant_pickup ON saas_leaders (tenant_id, pickup_point_id, status);
CREATE INDEX idx_addresses_tenant_member ON saas_member_addresses (tenant_id, member_id, is_default);
CREATE INDEX idx_batches_tenant_date ON saas_delivery_batches (tenant_id, batch_date, status);
CREATE INDEX idx_commissions_tenant_status ON saas_commissions (tenant_id, status, created_at);
CREATE INDEX idx_aftersales_tenant_status ON saas_after_sales (tenant_id, status, created_at);
CREATE INDEX idx_aftersales_member ON saas_after_sales (tenant_id, member_id, created_at);

INSERT INTO saas_communities (tenant_id, name, address, contact_name, contact_phone, enabled)
SELECT t.id, '邻里团示范社区', '示范社区东门服务中心', '社区运营', '13800000000', TRUE
FROM saas_tenants t
WHERE t.code = 't-default'
  AND NOT EXISTS (SELECT 1 FROM saas_communities c WHERE c.tenant_id = t.id);

INSERT INTO saas_pickup_points (tenant_id, community_id, name, address, contact_name, contact_phone, enabled)
SELECT c.tenant_id, c.id, '东门自提点', '示范社区东门服务中心', '社区运营', '13800000000', TRUE
FROM saas_communities c
JOIN saas_tenants t ON t.id = c.tenant_id
WHERE t.code = 't-default'
  AND NOT EXISTS (SELECT 1 FROM saas_pickup_points p WHERE p.tenant_id = c.tenant_id);
