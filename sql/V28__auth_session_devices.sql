ALTER TABLE saas_refresh_sessions ADD COLUMN client_label VARCHAR(120) NULL;
ALTER TABLE saas_refresh_sessions ADD COLUMN ip_address VARCHAR(64) NULL;
ALTER TABLE saas_refresh_sessions ADD COLUMN user_agent VARCHAR(512) NULL;

CREATE INDEX idx_refresh_active_principal
  ON saas_refresh_sessions (tenant_id, principal_type, principal_id, revoked_at, expires_at);
