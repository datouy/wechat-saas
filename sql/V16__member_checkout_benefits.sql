ALTER TABLE saas_orders ADD COLUMN member_level_id BIGINT NULL;
ALTER TABLE saas_orders ADD COLUMN member_level_name VARCHAR(60);
ALTER TABLE saas_orders ADD COLUMN member_discount_cent BIGINT NOT NULL DEFAULT 0;

CREATE INDEX idx_orders_tenant_member_level ON saas_orders (tenant_id, member_level_id);
CREATE INDEX idx_orders_tenant_marketing ON saas_orders (tenant_id, marketing_activity_id, marketing_type);
CREATE INDEX idx_points_ledger_member_ref ON saas_points_ledger (tenant_id, member_id, ref_id);
