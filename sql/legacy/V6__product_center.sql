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
