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
