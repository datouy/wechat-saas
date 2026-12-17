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
