ALTER TABLE saas_users ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE saas_users ADD COLUMN mfa_secret_cipher VARCHAR(1024) NULL;
ALTER TABLE saas_users ADD COLUMN mfa_enabled BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE saas_refresh_sessions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  principal_type VARCHAR(24) NOT NULL,
  principal_id BIGINT NOT NULL,
  tenant_id BIGINT NOT NULL,
  family_id VARCHAR(64) NOT NULL,
  token_hash VARCHAR(64) NOT NULL,
  replaced_by_hash VARCHAR(64) NULL,
  token_version BIGINT NOT NULL,
  expires_at TIMESTAMP NOT NULL,
  revoked_at TIMESTAMP NULL,
  last_used_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_refresh_session_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_refresh_session_hash UNIQUE (token_hash)
);
CREATE INDEX idx_refresh_principal ON saas_refresh_sessions (principal_type, principal_id, revoked_at);
CREATE INDEX idx_refresh_family ON saas_refresh_sessions (family_id, revoked_at);
CREATE INDEX idx_refresh_expiry ON saas_refresh_sessions (expires_at);

UPDATE saas_tenant_wechat_configs SET app_id = NULL WHERE app_id IS NOT NULL AND TRIM(app_id) = '';
CREATE UNIQUE INDEX uk_tenant_wechat_app_id ON saas_tenant_wechat_configs (app_id);
