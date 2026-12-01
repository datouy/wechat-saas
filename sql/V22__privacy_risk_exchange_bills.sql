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
