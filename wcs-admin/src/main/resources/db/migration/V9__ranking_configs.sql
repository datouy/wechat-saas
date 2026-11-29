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
