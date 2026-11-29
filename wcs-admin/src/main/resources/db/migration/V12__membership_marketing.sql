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
