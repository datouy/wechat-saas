CREATE TABLE saas_service_plans (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(48) NOT NULL,
  name VARCHAR(80) NOT NULL,
  description VARCHAR(500) NULL,
  price_cent BIGINT NOT NULL DEFAULT 0,
  billing_months INT NOT NULL DEFAULT 1,
  trial_days INT NOT NULL DEFAULT 14,
  grace_days INT NOT NULL DEFAULT 7,
  max_members INT NOT NULL,
  max_products INT NOT NULL,
  max_staff INT NOT NULL,
  max_stores INT NOT NULL,
  max_storage_mb INT NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_service_plan_code UNIQUE (code)
);

INSERT INTO saas_service_plans
  (code, name, description, price_cent, billing_months, trial_days, grace_days,
   max_members, max_products, max_staff, max_stores, max_storage_mb, active)
VALUES
  ('STANDARD', '标准版', '适合单店社区经营与日常团购', 9900, 1, 14, 7, 10000, 2000, 20, 1, 2048, TRUE),
  ('PROFESSIONAL', '专业版', '适合多门店、精细化会员运营与营销', 29900, 1, 14, 7, 50000, 10000, 80, 10, 10240, TRUE),
  ('ENTERPRISE', '企业版', '适合连锁品牌与大规模多租户运营', 99900, 1, 30, 14, 500000, 100000, 500, 100, 102400, TRUE);

CREATE TABLE saas_tenant_subscriptions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  plan_code VARCHAR(48) NOT NULL,
  status VARCHAR(24) NOT NULL,
  current_period_start TIMESTAMP NOT NULL,
  current_period_end TIMESTAMP NULL,
  trial_ends_at TIMESTAMP NULL,
  grace_ends_at TIMESTAMP NULL,
  auto_renew BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_subscription_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_subscription_tenant UNIQUE (tenant_id)
);

CREATE INDEX idx_subscription_due ON saas_tenant_subscriptions (status, current_period_end, grace_ends_at);

INSERT INTO saas_tenant_subscriptions
  (tenant_id, plan_code, status, current_period_start, current_period_end, trial_ends_at,
   grace_ends_at, auto_renew, created_at, updated_at)
SELECT t.id,
       UPPER(t.plan_code),
       CASE
         WHEN t.status = 'ACTIVE' AND (t.expires_at IS NULL OR t.expires_at > CURRENT_TIMESTAMP) THEN 'ACTIVE'
         ELSE 'EXPIRED'
       END,
       COALESCE(t.created_at, CURRENT_TIMESTAMP),
       t.expires_at,
       NULL,
       NULL,
       FALSE,
       CURRENT_TIMESTAMP,
       CURRENT_TIMESTAMP
FROM saas_tenants t
WHERE NOT EXISTS (SELECT 1 FROM saas_tenant_subscriptions s WHERE s.tenant_id = t.id);

CREATE TABLE saas_subscription_invoices (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  subscription_id BIGINT NOT NULL,
  invoice_no VARCHAR(64) NOT NULL,
  renewal_key VARCHAR(120) NOT NULL,
  plan_code VARCHAR(48) NOT NULL,
  amount_cent BIGINT NOT NULL,
  billing_cycles INT NOT NULL,
  coverage_start TIMESTAMP NOT NULL,
  coverage_end TIMESTAMP NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'ISSUED',
  invoice_title VARCHAR(160) NULL,
  tax_no VARCHAR(64) NULL,
  email VARCHAR(120) NULL,
  download_url VARCHAR(500) NULL,
  issued_at TIMESTAMP NOT NULL,
  paid_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_subscription_invoice_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_subscription_invoice_subscription FOREIGN KEY (subscription_id) REFERENCES saas_tenant_subscriptions(id),
  CONSTRAINT uk_subscription_invoice_no UNIQUE (invoice_no),
  CONSTRAINT uk_subscription_renewal_key UNIQUE (renewal_key)
);

CREATE INDEX idx_subscription_invoice_tenant ON saas_subscription_invoices (tenant_id, status, created_at);
