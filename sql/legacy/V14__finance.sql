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
