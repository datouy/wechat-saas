-- 邻里团 SaaS 完整数据库初始化脚本
-- 此文件由历史迁移合并生成；新环境只执行此版本。

-- V1
CREATE TABLE saas_tenants (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(48) NOT NULL UNIQUE,
  name VARCHAR(80) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE saas_users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  username VARCHAR(64) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  display_name VARCHAR(80) NOT NULL,
  role VARCHAR(24) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_users_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_users_tenant_username UNIQUE (tenant_id, username)
);

CREATE TABLE saas_members (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  openid VARCHAR(96) NOT NULL,
  nickname VARCHAR(80) NOT NULL,
  phone VARCHAR(32),
  points BIGINT NOT NULL DEFAULT 0,
  total_spent_cent BIGINT NOT NULL DEFAULT 0,
  order_count INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_members_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_members_tenant_openid UNIQUE (tenant_id, openid)
);

CREATE TABLE saas_categories (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  name VARCHAR(40) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_categories_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE TABLE saas_products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  category_id BIGINT,
  name VARCHAR(80) NOT NULL,
  description VARCHAR(500),
  image_url VARCHAR(500),
  price_cent BIGINT NOT NULL,
  original_price_cent BIGINT NOT NULL,
  stock INT NOT NULL DEFAULT 0,
  sales INT NOT NULL DEFAULT 0,
  on_sale BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_products_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES saas_categories(id)
);

CREATE TABLE saas_orders (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  order_no VARCHAR(40) NOT NULL UNIQUE,
  status VARCHAR(24) NOT NULL,
  payment_mode VARCHAR(24) NOT NULL,
  goods_amount_cent BIGINT NOT NULL,
  pay_amount_cent BIGINT NOT NULL,
  remark VARCHAR(200),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  paid_at TIMESTAMP NULL,
  cancelled_at TIMESTAMP NULL,
  CONSTRAINT fk_orders_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_orders_member FOREIGN KEY (member_id) REFERENCES saas_members(id)
);

CREATE TABLE saas_order_items (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  product_name VARCHAR(80) NOT NULL,
  unit_price_cent BIGINT NOT NULL,
  quantity INT NOT NULL,
  subtotal_cent BIGINT NOT NULL,
  CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES saas_orders(id),
  CONSTRAINT fk_order_items_product FOREIGN KEY (product_id) REFERENCES saas_products(id)
);

CREATE TABLE saas_audit_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  actor_type VARCHAR(24) NOT NULL,
  actor_id BIGINT,
  action VARCHAR(80) NOT NULL,
  resource VARCHAR(80),
  resource_id VARCHAR(80),
  detail VARCHAR(1000),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_audit_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE INDEX idx_products_tenant_created ON saas_products (tenant_id, created_at);
CREATE INDEX idx_orders_tenant_created ON saas_orders (tenant_id, created_at);
CREATE INDEX idx_orders_tenant_status ON saas_orders (tenant_id, status);
CREATE INDEX idx_audit_tenant_created ON saas_audit_logs (tenant_id, created_at);

-- V2
ALTER TABLE saas_orders ADD COLUMN delivered_at TIMESTAMP NULL;
ALTER TABLE saas_orders ADD COLUMN completed_at TIMESTAMP NULL;
ALTER TABLE saas_orders ADD COLUMN logistics_company VARCHAR(50);
ALTER TABLE saas_orders ADD COLUMN logistics_no VARCHAR(64);
ALTER TABLE saas_orders ADD COLUMN refunded_amount_cent BIGINT NOT NULL DEFAULT 0;

ALTER TABLE saas_audit_logs ADD COLUMN actor_name VARCHAR(80);

CREATE TABLE saas_inventory_adjustments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  product_name VARCHAR(80) NOT NULL,
  before_stock INT NOT NULL,
  delta INT NOT NULL,
  after_stock INT NOT NULL,
  reason VARCHAR(200) NOT NULL,
  actor_id BIGINT,
  actor_name VARCHAR(80),
  undone_at TIMESTAMP NULL,
  reversed_adjustment_id BIGINT,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_inventory_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_inventory_product FOREIGN KEY (product_id) REFERENCES saas_products(id)
);

CREATE TABLE saas_order_refunds (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  order_no VARCHAR(40) NOT NULL,
  refund_no VARCHAR(48) NOT NULL,
  amount_cent BIGINT NOT NULL,
  reason VARCHAR(200) NOT NULL,
  status VARCHAR(24) NOT NULL,
  idempotency_key VARCHAR(96),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_refund_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_refund_order FOREIGN KEY (order_id) REFERENCES saas_orders(id),
  CONSTRAINT uk_refund_idempotency UNIQUE (tenant_id, idempotency_key)
);

CREATE TABLE saas_points_ledger (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  change_amount BIGINT NOT NULL,
  reason VARCHAR(200) NOT NULL,
  ref_id VARCHAR(80),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_points_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_points_member FOREIGN KEY (member_id) REFERENCES saas_members(id)
);

CREATE INDEX idx_inventory_tenant_product ON saas_inventory_adjustments (tenant_id, product_id, created_at);
CREATE INDEX idx_refunds_tenant_order ON saas_order_refunds (tenant_id, order_id, created_at);
CREATE INDEX idx_points_tenant_member ON saas_points_ledger (tenant_id, member_id, created_at);

-- V3
CREATE TABLE saas_coupon_templates (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  name VARCHAR(40) NOT NULL,
  threshold_cent BIGINT NOT NULL DEFAULT 0,
  amount_cent BIGINT NOT NULL,
  valid_days INT NOT NULL DEFAULT 30,
  limit_per_member INT NOT NULL DEFAULT 1,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_coupon_tpl_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE TABLE saas_coupons (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  template_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  name VARCHAR(40) NOT NULL,
  threshold_cent BIGINT NOT NULL,
  amount_cent BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL,
  expire_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  reserved_order_id BIGINT,
  used_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_coupon_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_coupon_tpl FOREIGN KEY (template_id) REFERENCES saas_coupon_templates(id),
  CONSTRAINT fk_coupon_member FOREIGN KEY (member_id) REFERENCES saas_members(id)
);

CREATE TABLE saas_group_buys (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  title VARCHAR(80) NOT NULL,
  group_price_cent BIGINT NOT NULL,
  min_participants INT NOT NULL,
  max_participants INT NOT NULL,
  status VARCHAR(24) NOT NULL,
  start_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  end_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  success_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_group_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_group_product FOREIGN KEY (product_id) REFERENCES saas_products(id)
);

CREATE TABLE saas_group_buy_participants (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  group_buy_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  role VARCHAR(24) NOT NULL,
  joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_group_participant_group FOREIGN KEY (group_buy_id) REFERENCES saas_group_buys(id),
  CONSTRAINT fk_group_participant_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT uk_group_participant UNIQUE (group_buy_id, member_id)
);

CREATE TABLE saas_forms (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  title VARCHAR(80) NOT NULL,
  description VARCHAR(300),
  fields_json TEXT NOT NULL,
  status VARCHAR(24) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_form_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE TABLE saas_form_submissions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  form_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  answers_json TEXT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_submission_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_submission_form FOREIGN KEY (form_id) REFERENCES saas_forms(id),
  CONSTRAINT fk_submission_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT uk_form_member UNIQUE (form_id, member_id)
);

CREATE TABLE saas_appointment_services (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  name VARCHAR(40) NOT NULL,
  price_cent BIGINT NOT NULL DEFAULT 0,
  duration_minutes INT NOT NULL DEFAULT 60,
  capacity_per_slot INT NOT NULL DEFAULT 1,
  slots_json TEXT NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_appt_service_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE TABLE saas_appointments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  service_id BIGINT NOT NULL,
  service_name VARCHAR(40) NOT NULL,
  member_id BIGINT NOT NULL,
  appointment_date VARCHAR(10) NOT NULL,
  slot VARCHAR(10) NOT NULL,
  note VARCHAR(100),
  status VARCHAR(24) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  cancelled_at TIMESTAMP NULL,
  completed_at TIMESTAMP NULL,
  CONSTRAINT fk_appt_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_appt_service FOREIGN KEY (service_id) REFERENCES saas_appointment_services(id),
  CONSTRAINT fk_appt_member FOREIGN KEY (member_id) REFERENCES saas_members(id)
);

CREATE TABLE saas_subscription_authorizations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  decisions_json TEXT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_sub_auth_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_sub_auth_member FOREIGN KEY (member_id) REFERENCES saas_members(id)
);

CREATE TABLE saas_notification_outbox (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT,
  event VARCHAR(40) NOT NULL,
  title VARCHAR(80),
  template_id VARCHAR(128),
  page VARCHAR(200),
  payload_json TEXT,
  status VARCHAR(24) NOT NULL,
  attempts INT NOT NULL DEFAULT 0,
  next_attempt_at TIMESTAMP NULL,
  error VARCHAR(500),
  sent_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_outbox_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE INDEX idx_coupons_tenant_member ON saas_coupons (tenant_id, member_id, status);
CREATE INDEX idx_group_buys_tenant_status ON saas_group_buys (tenant_id, status, end_at);
CREATE INDEX idx_forms_tenant_status ON saas_forms (tenant_id, status);
CREATE INDEX idx_appointments_tenant_slot ON saas_appointments (tenant_id, service_id, appointment_date, slot, status);
CREATE INDEX idx_outbox_tenant_status ON saas_notification_outbox (tenant_id, status, next_attempt_at);

-- V4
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
  CONSTRAINT fk_cart_product FOREIGN KEY (product_id) REFERENCES saas_products(id)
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

-- V5
ALTER TABLE saas_orders ADD COLUMN refund_processing_amount_cent BIGINT NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX uk_refunds_tenant_refund_no ON saas_order_refunds (tenant_id, refund_no);

-- V6
ALTER TABLE saas_categories ADD COLUMN parent_id BIGINT NULL;
ALTER TABLE saas_categories ADD COLUMN image_url VARCHAR(500);
ALTER TABLE saas_categories ADD COLUMN enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE saas_categories ADD COLUMN updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE saas_products ADD COLUMN detail_html TEXT;
ALTER TABLE saas_products ADD COLUMN gallery_json TEXT;
ALTER TABLE saas_products ADD COLUMN unit VARCHAR(24);
ALTER TABLE saas_products ADD COLUMN search_text VARCHAR(1000);
UPDATE saas_products SET gallery_json = '[]', unit = '件',
  search_text = LOWER(CONCAT(COALESCE(name, ''), ' ', COALESCE(description, '')));

CREATE TABLE saas_product_specs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  name VARCHAR(40) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_product_spec_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_product_spec_product FOREIGN KEY (product_id) REFERENCES saas_products(id)
);

CREATE TABLE saas_product_spec_values (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  spec_id BIGINT NOT NULL,
  spec_value VARCHAR(80) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  CONSTRAINT fk_spec_value_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_spec_value_product FOREIGN KEY (product_id) REFERENCES saas_products(id),
  CONSTRAINT fk_spec_value_spec FOREIGN KEY (spec_id) REFERENCES saas_product_specs(id)
);

CREATE TABLE saas_product_skus (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  sku_code VARCHAR(64) NOT NULL,
  spec_json TEXT NOT NULL,
  spec_name VARCHAR(160) NOT NULL,
  price_cent BIGINT NOT NULL,
  original_price_cent BIGINT NOT NULL,
  stock INT NOT NULL DEFAULT 0,
  sales INT NOT NULL DEFAULT 0,
  image_url VARCHAR(500),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_sku_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_sku_product FOREIGN KEY (product_id) REFERENCES saas_products(id),
  CONSTRAINT uk_sku_tenant_code UNIQUE (tenant_id, sku_code)
);

INSERT INTO saas_product_skus
  (tenant_id, product_id, sku_code, spec_json, spec_name, price_cent, original_price_cent,
   stock, sales, image_url, enabled)
SELECT tenant_id, id, CONCAT('DEFAULT-', id), '{}', '默认规格', price_cent, original_price_cent,
       stock, sales, image_url, TRUE
FROM saas_products p
WHERE NOT EXISTS (SELECT 1 FROM saas_product_skus s WHERE s.product_id = p.id);

ALTER TABLE saas_cart_items ADD COLUMN sku_id BIGINT NULL;
UPDATE saas_cart_items c
SET sku_id = (SELECT MIN(s.id) FROM saas_product_skus s WHERE s.product_id = c.product_id);

ALTER TABLE saas_order_items ADD COLUMN sku_id BIGINT NULL;
ALTER TABLE saas_order_items ADD COLUMN sku_name VARCHAR(160);
UPDATE saas_order_items i
SET sku_id = (SELECT MIN(s.id) FROM saas_product_skus s WHERE s.product_id = i.product_id),
    sku_name = '默认规格';

ALTER TABLE saas_inventory_adjustments ADD COLUMN sku_id BIGINT NULL;
ALTER TABLE saas_inventory_adjustments ADD COLUMN sku_name VARCHAR(160);

CREATE INDEX idx_categories_tenant_parent ON saas_categories (tenant_id, parent_id, sort_order);
CREATE INDEX idx_products_tenant_category_sale ON saas_products (tenant_id, category_id, on_sale, created_at);
CREATE INDEX idx_products_tenant_sale_price ON saas_products (tenant_id, on_sale, price_cent);
CREATE INDEX idx_products_tenant_sale_sales ON saas_products (tenant_id, on_sale, sales, created_at);
CREATE INDEX idx_skus_tenant_product ON saas_product_skus (tenant_id, product_id, enabled);
CREATE INDEX idx_specs_tenant_product ON saas_product_specs (tenant_id, product_id, sort_order);
CREATE INDEX idx_spec_values_tenant_spec ON saas_product_spec_values (tenant_id, spec_id, sort_order);

CREATE INDEX idx_cart_tenant_product ON saas_cart_items (tenant_id, product_id);
CREATE INDEX idx_cart_member ON saas_cart_items (member_id);
CREATE UNIQUE INDEX uk_cart_member_sku ON saas_cart_items (tenant_id, member_id, sku_id);

-- V7
ALTER TABLE saas_group_buys ADD COLUMN sku_id BIGINT NULL;
ALTER TABLE saas_group_buys ADD COLUMN description VARCHAR(500);
ALTER TABLE saas_group_buys ADD COLUMN cover_image_url VARCHAR(500);
ALTER TABLE saas_group_buys ADD COLUMN max_per_member INT NOT NULL DEFAULT 1;
ALTER TABLE saas_group_buys ADD COLUMN session_expire_minutes INT NOT NULL DEFAULT 1440;

ALTER TABLE saas_orders ADD COLUMN group_buy_session_id BIGINT NULL;

CREATE TABLE saas_group_buy_sessions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  activity_id BIGINT NOT NULL,
  invite_code VARCHAR(32) NOT NULL,
  leader_member_id BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
  required_participants INT NOT NULL,
  max_participants INT NOT NULL,
  end_at TIMESTAMP NOT NULL,
  success_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_group_session_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_group_session_activity FOREIGN KEY (activity_id) REFERENCES saas_group_buys(id),
  CONSTRAINT fk_group_session_leader FOREIGN KEY (leader_member_id) REFERENCES saas_members(id),
  CONSTRAINT uk_group_session_invite UNIQUE (tenant_id, invite_code)
);

CREATE TABLE saas_group_buy_session_members (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  activity_id BIGINT NOT NULL,
  session_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  role VARCHAR(24) NOT NULL,
  order_id BIGINT NULL,
  order_no VARCHAR(40),
  payment_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  paid_at TIMESTAMP NULL,
  refunded_at TIMESTAMP NULL,
  CONSTRAINT fk_group_member_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_group_member_activity FOREIGN KEY (activity_id) REFERENCES saas_group_buys(id),
  CONSTRAINT fk_group_member_session FOREIGN KEY (session_id) REFERENCES saas_group_buy_sessions(id),
  CONSTRAINT fk_group_member_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT uk_group_activity_member UNIQUE (tenant_id, activity_id, member_id)
);

CREATE INDEX idx_group_sessions_activity ON saas_group_buy_sessions (tenant_id, activity_id, status, end_at);
CREATE INDEX idx_group_sessions_expiry ON saas_group_buy_sessions (status, end_at);
CREATE INDEX idx_group_members_session ON saas_group_buy_session_members (tenant_id, session_id, payment_status);
CREATE INDEX idx_group_members_order ON saas_group_buy_session_members (tenant_id, order_id);

-- V8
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

-- V9
CREATE TABLE saas_ranking_configs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  ranking_type VARCHAR(24) NOT NULL,
  title VARCHAR(80) NOT NULL,
  period_days INT NOT NULL DEFAULT 7,
  limit_size INT NOT NULL DEFAULT 10,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_ranking_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_ranking_tenant_type UNIQUE (tenant_id, ranking_type)
);

-- V10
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

-- V11
CREATE TABLE saas_service_conversations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
  assigned_user_id BIGINT NULL,
  last_message_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_service_conversation_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_service_conversation_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT uk_service_conversation_member UNIQUE (tenant_id, member_id)
);

CREATE TABLE saas_service_messages (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  conversation_id BIGINT NOT NULL,
  sender_type VARCHAR(24) NOT NULL,
  sender_id BIGINT NULL,
  content VARCHAR(2000) NOT NULL,
  read_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_service_message_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_service_message_conversation FOREIGN KEY (conversation_id) REFERENCES saas_service_conversations(id)
);

CREATE INDEX idx_service_conversations_tenant_status ON saas_service_conversations (tenant_id, status, last_message_at);
CREATE INDEX idx_service_messages_conversation_time ON saas_service_messages (conversation_id, created_at);

-- V12
CREATE TABLE saas_member_levels (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  name VARCHAR(60) NOT NULL,
  min_spent_cent BIGINT NOT NULL DEFAULT 0,
  min_orders INT NOT NULL DEFAULT 0,
  points_multiplier_bps INT NOT NULL DEFAULT 10000,
  discount_bps INT NOT NULL DEFAULT 10000,
  free_shipping BOOLEAN NOT NULL DEFAULT FALSE,
  benefits_json TEXT,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_member_level_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

ALTER TABLE saas_members ADD COLUMN level_id BIGINT NULL;
ALTER TABLE saas_members ADD COLUMN growth BIGINT NOT NULL DEFAULT 0;

CREATE TABLE saas_member_tags (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  name VARCHAR(40) NOT NULL,
  color VARCHAR(20),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_member_tag_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_member_tag_name UNIQUE (tenant_id, name)
);

CREATE TABLE saas_member_tag_links (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  tag_id BIGINT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_member_tag_link_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_member_tag_link_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT fk_member_tag_link_tag FOREIGN KEY (tag_id) REFERENCES saas_member_tags(id),
  CONSTRAINT uk_member_tag_link UNIQUE (tenant_id, member_id, tag_id)
);

CREATE TABLE saas_points_products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  name VARCHAR(80) NOT NULL,
  image_url VARCHAR(500),
  points_cost BIGINT NOT NULL,
  stock INT NOT NULL DEFAULT 0,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_points_product_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE TABLE saas_points_redemptions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  points_cost BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'COMPLETED',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_points_redemption_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_points_redemption_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT fk_points_redemption_product FOREIGN KEY (product_id) REFERENCES saas_points_products(id)
);

CREATE TABLE saas_marketing_campaigns (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  name VARCHAR(80) NOT NULL,
  audience_type VARCHAR(24) NOT NULL,
  level_id BIGINT NULL,
  tag_id BIGINT NULL,
  min_orders INT NOT NULL DEFAULT 0,
  coupon_template_id BIGINT NULL,
  message_title VARCHAR(120) NOT NULL,
  message_content VARCHAR(1000) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
  recipient_count INT NOT NULL DEFAULT 0,
  sent_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_marketing_campaign_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_marketing_campaign_level FOREIGN KEY (level_id) REFERENCES saas_member_levels(id),
  CONSTRAINT fk_marketing_campaign_tag FOREIGN KEY (tag_id) REFERENCES saas_member_tags(id),
  CONSTRAINT fk_marketing_campaign_coupon FOREIGN KEY (coupon_template_id) REFERENCES saas_coupon_templates(id)
);

CREATE TABLE saas_marketing_messages (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  campaign_id BIGINT NOT NULL,
  title VARCHAR(120) NOT NULL,
  content VARCHAR(1000) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'UNREAD',
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  read_at TIMESTAMP NULL,
  CONSTRAINT fk_marketing_message_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_marketing_message_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT fk_marketing_message_campaign FOREIGN KEY (campaign_id) REFERENCES saas_marketing_campaigns(id)
);

CREATE INDEX idx_member_levels_tenant_rules ON saas_member_levels (tenant_id, enabled, min_spent_cent, min_orders);
CREATE INDEX idx_member_tag_links_member ON saas_member_tag_links (tenant_id, member_id, tag_id);
CREATE INDEX idx_points_products_tenant ON saas_points_products (tenant_id, enabled, points_cost);
CREATE INDEX idx_marketing_messages_member ON saas_marketing_messages (tenant_id, member_id, status, created_at);

-- V13
CREATE TABLE saas_store_banners (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  title VARCHAR(80),
  image_url VARCHAR(500) NOT NULL,
  link_url VARCHAR(500),
  sort_order INT NOT NULL DEFAULT 0,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_banner_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE TABLE saas_store_pages (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  slug VARCHAR(80) NOT NULL,
  title VARCHAR(120) NOT NULL,
  blocks_json TEXT NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
  published_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_store_page_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_store_page_slug UNIQUE (tenant_id, slug)
);

CREATE TABLE saas_content_posts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  title VARCHAR(120) NOT NULL,
  cover_url VARCHAR(500),
  summary VARCHAR(300),
  content_html TEXT,
  product_ids_json TEXT,
  status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
  published_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_content_post_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE INDEX idx_store_banners_tenant ON saas_store_banners (tenant_id, enabled, sort_order);
CREATE INDEX idx_content_posts_tenant_status ON saas_content_posts (tenant_id, status, published_at);

-- V14
CREATE TABLE saas_gateway_transactions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  order_no VARCHAR(40) NOT NULL,
  transaction_no VARCHAR(80) NOT NULL,
  external_transaction_id VARCHAR(120),
  channel VARCHAR(24) NOT NULL,
  direction VARCHAR(16) NOT NULL,
  amount_cent BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL,
  occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_gateway_tx_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_gateway_tx_order FOREIGN KEY (order_id) REFERENCES saas_orders(id),
  CONSTRAINT uk_gateway_tx_no UNIQUE (tenant_id, transaction_no)
);

CREATE TABLE saas_leader_accounts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  leader_id BIGINT NOT NULL,
  pending_cent BIGINT NOT NULL DEFAULT 0,
  available_cent BIGINT NOT NULL DEFAULT 0,
  frozen_cent BIGINT NOT NULL DEFAULT 0,
  withdrawn_cent BIGINT NOT NULL DEFAULT 0,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_leader_account_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_leader_account_leader FOREIGN KEY (leader_id) REFERENCES saas_leaders(id),
  CONSTRAINT uk_leader_account UNIQUE (tenant_id, leader_id)
);

CREATE TABLE saas_leader_withdrawals (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  leader_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  amount_cent BIGINT NOT NULL,
  account_name VARCHAR(80) NOT NULL,
  account_no VARCHAR(120) NOT NULL,
  bank_name VARCHAR(120),
  status VARCHAR(24) NOT NULL DEFAULT 'REQUESTED',
  review_note VARCHAR(300),
  reviewed_by BIGINT NULL,
  reviewed_at TIMESTAMP NULL,
  paid_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_withdrawal_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_withdrawal_leader FOREIGN KEY (leader_id) REFERENCES saas_leaders(id),
  CONSTRAINT fk_withdrawal_member FOREIGN KEY (member_id) REFERENCES saas_members(id)
);

CREATE INDEX idx_gateway_tx_tenant_time ON saas_gateway_transactions (tenant_id, occurred_at, direction, status);
CREATE INDEX idx_withdrawals_tenant_status ON saas_leader_withdrawals (tenant_id, status, created_at);

-- V15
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

-- V16
ALTER TABLE saas_orders ADD COLUMN member_level_id BIGINT NULL;
ALTER TABLE saas_orders ADD COLUMN member_level_name VARCHAR(60);
ALTER TABLE saas_orders ADD COLUMN member_discount_cent BIGINT NOT NULL DEFAULT 0;

CREATE INDEX idx_orders_tenant_member_level ON saas_orders (tenant_id, member_level_id);
CREATE INDEX idx_orders_tenant_marketing ON saas_orders (tenant_id, marketing_activity_id, marketing_type);
CREATE INDEX idx_points_ledger_member_ref ON saas_points_ledger (tenant_id, member_id, ref_id);

-- V17
CREATE TABLE saas_seckill_order_requests (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  activity_id BIGINT NOT NULL,
  request_no VARCHAR(48) NOT NULL,
  idempotency_key VARCHAR(96) NOT NULL,
  product_id BIGINT NOT NULL,
  sku_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  delivery_type VARCHAR(24) NOT NULL,
  pickup_point_id BIGINT NULL,
  address_id BIGINT NULL,
  coupon_id BIGINT NULL,
  remark VARCHAR(200),
  status VARCHAR(24) NOT NULL DEFAULT 'REQUESTED',
  order_id BIGINT NULL,
  error_message VARCHAR(500),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_seckill_request_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_seckill_request_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT fk_seckill_request_activity FOREIGN KEY (activity_id) REFERENCES saas_marketing_activities(id),
  CONSTRAINT uk_seckill_request_no UNIQUE (request_no),
  CONSTRAINT uk_seckill_request_idem UNIQUE (tenant_id, idempotency_key)
);

CREATE INDEX idx_seckill_request_queue ON saas_seckill_order_requests (status, created_at);
CREATE INDEX idx_seckill_request_member ON saas_seckill_order_requests (tenant_id, member_id, activity_id, created_at);

-- V18
CREATE TABLE saas_assets (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  asset_key VARCHAR(120) NOT NULL,
  original_name VARCHAR(255) NOT NULL,
  mime_type VARCHAR(100) NOT NULL,
  size_bytes BIGINT NOT NULL,
  provider VARCHAR(24) NOT NULL,
  url VARCHAR(500) NOT NULL,
  created_by BIGINT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_asset_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_asset_key UNIQUE (tenant_id, asset_key)
);

CREATE INDEX idx_assets_tenant_time ON saas_assets (tenant_id, created_at);

-- V19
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

-- V20
CREATE TABLE saas_stores (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  code VARCHAR(40) NOT NULL,
  name VARCHAR(100) NOT NULL,
  address VARCHAR(255),
  phone VARCHAR(32),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  is_default BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_store_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_store_code UNIQUE (tenant_id, code)
);

CREATE TABLE saas_warehouses (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  code VARCHAR(40) NOT NULL,
  name VARCHAR(100) NOT NULL,
  address VARCHAR(255),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  is_default BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_warehouse_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_warehouse_store FOREIGN KEY (store_id) REFERENCES saas_stores(id),
  CONSTRAINT uk_warehouse_code UNIQUE (tenant_id, code)
);

CREATE TABLE saas_warehouse_stocks (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  warehouse_id BIGINT NOT NULL,
  sku_id BIGINT NOT NULL,
  stock INT NOT NULL DEFAULT 0,
  locked_stock INT NOT NULL DEFAULT 0,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_warehouse_stock_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_warehouse_stock_warehouse FOREIGN KEY (warehouse_id) REFERENCES saas_warehouses(id),
  CONSTRAINT fk_warehouse_stock_sku FOREIGN KEY (sku_id) REFERENCES saas_product_skus(id),
  CONSTRAINT uk_warehouse_stock UNIQUE (tenant_id, warehouse_id, sku_id)
);

ALTER TABLE saas_users ADD COLUMN store_id BIGINT NULL;
ALTER TABLE saas_users ADD COLUMN permissions_json TEXT;
ALTER TABLE saas_orders ADD COLUMN store_id BIGINT NULL;
ALTER TABLE saas_orders ADD COLUMN warehouse_id BIGINT NULL;
ALTER TABLE saas_tenants ADD COLUMN plan_code VARCHAR(32) NOT NULL DEFAULT 'STANDARD';
ALTER TABLE saas_tenants ADD COLUMN max_members INT NOT NULL DEFAULT 10000;
ALTER TABLE saas_tenants ADD COLUMN max_products INT NOT NULL DEFAULT 2000;
ALTER TABLE saas_tenants ADD COLUMN max_staff INT NOT NULL DEFAULT 20;
ALTER TABLE saas_tenants ADD COLUMN max_stores INT NOT NULL DEFAULT 1;
ALTER TABLE saas_tenants ADD COLUMN max_storage_mb INT NOT NULL DEFAULT 2048;

INSERT INTO saas_stores (tenant_id, code, name, enabled, is_default)
SELECT id, 'default', CONCAT(name, '默认门店'), TRUE, TRUE FROM saas_tenants;

INSERT INTO saas_warehouses (tenant_id, store_id, code, name, enabled, is_default)
SELECT s.tenant_id, s.id, 'default', CONCAT(s.name, '默认仓'), TRUE, TRUE
FROM saas_stores s WHERE s.code = 'default';

INSERT INTO saas_warehouse_stocks (tenant_id, warehouse_id, sku_id, stock, locked_stock)
SELECT w.tenant_id, w.id, sku.id, sku.stock, 0
FROM saas_warehouses w
JOIN saas_product_skus sku ON sku.tenant_id = w.tenant_id
WHERE w.code = 'default';

UPDATE saas_orders o SET store_id = (
  SELECT s.id FROM saas_stores s WHERE s.tenant_id = o.tenant_id AND s.is_default = TRUE LIMIT 1
) WHERE o.store_id IS NULL;

UPDATE saas_orders o SET warehouse_id = (
  SELECT w.id FROM saas_warehouses w WHERE w.tenant_id = o.tenant_id AND w.is_default = TRUE LIMIT 1
) WHERE o.warehouse_id IS NULL;

CREATE INDEX idx_store_tenant_default ON saas_stores (tenant_id, enabled, is_default);
CREATE INDEX idx_warehouse_tenant_store ON saas_warehouses (tenant_id, store_id, enabled);
CREATE INDEX idx_orders_tenant_store ON saas_orders (tenant_id, store_id, created_at);
CREATE INDEX idx_users_tenant_store ON saas_users (tenant_id, store_id, status);

-- V21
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

-- V22
CREATE TABLE saas_privacy_consents (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  policy_version VARCHAR(40) NOT NULL,
  scopes_json TEXT NOT NULL,
  status VARCHAR(24) NOT NULL,
  granted_at TIMESTAMP NULL,
  revoked_at TIMESTAMP NULL,
  ip_address VARCHAR(64),
  user_agent VARCHAR(300),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_privacy_consent_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_privacy_consent_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT uk_privacy_consent_member_version UNIQUE (tenant_id, member_id, policy_version)
);

CREATE TABLE saas_risk_events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  action_code VARCHAR(40) NOT NULL,
  subject_type VARCHAR(40),
  subject_id VARCHAR(80),
  decision VARCHAR(24) NOT NULL,
  risk_score INT NOT NULL DEFAULT 0,
  reason VARCHAR(300),
  metadata_json TEXT,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_risk_event_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_risk_event_member FOREIGN KEY (member_id) REFERENCES saas_members(id)
);

ALTER TABLE saas_after_sales ADD COLUMN exchange_company VARCHAR(50);
ALTER TABLE saas_after_sales ADD COLUMN exchange_tracking_no VARCHAR(64);
ALTER TABLE saas_after_sales ADD COLUMN exchange_shipped_at TIMESTAMP NULL;
ALTER TABLE saas_after_sales ADD COLUMN exchanged_at TIMESTAMP NULL;

CREATE TABLE saas_payment_bill_lines (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  bill_date DATE NOT NULL,
  transaction_id VARCHAR(100),
  order_no VARCHAR(64) NOT NULL,
  trade_state VARCHAR(40),
  amount_cent BIGINT NOT NULL DEFAULT 0,
  refund_cent BIGINT NOT NULL DEFAULT 0,
  channel VARCHAR(32),
  raw_json TEXT,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_payment_bill_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE INDEX idx_privacy_consents_tenant ON saas_privacy_consents (tenant_id, status, created_at);
CREATE INDEX idx_risk_events_tenant_time ON saas_risk_events (tenant_id, created_at, decision);
CREATE INDEX idx_payment_bill_tenant_date ON saas_payment_bill_lines (tenant_id, bill_date, order_no);

-- V23
UPDATE saas_tenant_wechat_configs SET mch_id = NULL WHERE mch_id = '';

CREATE UNIQUE INDEX uk_tenant_wechat_mch_id
  ON saas_tenant_wechat_configs (mch_id);

