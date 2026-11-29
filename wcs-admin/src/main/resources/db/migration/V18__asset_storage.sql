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
