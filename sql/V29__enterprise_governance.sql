-- Member account closure, granular marketing channels, after-sale evidence,
-- and private attachment classification.

ALTER TABLE saas_members ADD COLUMN closed_at TIMESTAMP NULL;

ALTER TABLE saas_marketing_campaigns ADD COLUMN channels_json TEXT NULL;

ALTER TABLE saas_after_sales ADD COLUMN order_item_id BIGINT NULL;
ALTER TABLE saas_after_sales ADD COLUMN evidence_json TEXT NULL;

ALTER TABLE saas_assets ADD COLUMN visibility VARCHAR(16) NOT NULL DEFAULT 'PUBLIC';
ALTER TABLE saas_assets ADD COLUMN member_id BIGINT NULL;

ALTER TABLE saas_subscription_invoices ADD COLUMN payment_channel VARCHAR(32) NULL;
ALTER TABLE saas_subscription_invoices ADD COLUMN payment_reference VARCHAR(120) NULL;

ALTER TABLE saas_members MODIFY COLUMN phone VARCHAR(128);
ALTER TABLE saas_member_addresses MODIFY COLUMN receiver_name VARCHAR(160) NOT NULL;
ALTER TABLE saas_member_addresses MODIFY COLUMN phone VARCHAR(128) NOT NULL;
ALTER TABLE saas_member_addresses MODIFY COLUMN detail VARCHAR(1024) NOT NULL;
ALTER TABLE saas_orders MODIFY COLUMN receiver_name VARCHAR(160);
ALTER TABLE saas_orders MODIFY COLUMN receiver_phone VARCHAR(128);
ALTER TABLE saas_orders MODIFY COLUMN delivery_address VARCHAR(1024);
ALTER TABLE saas_orders MODIFY COLUMN remark VARCHAR(1024);
ALTER TABLE saas_leader_withdrawals MODIFY COLUMN account_name VARCHAR(160) NOT NULL;
ALTER TABLE saas_leader_withdrawals MODIFY COLUMN account_no VARCHAR(256) NOT NULL;
ALTER TABLE saas_leader_withdrawals MODIFY COLUMN bank_name VARCHAR(256);
ALTER TABLE saas_after_sales MODIFY COLUMN reason VARCHAR(1200) NOT NULL;
ALTER TABLE saas_after_sales MODIFY COLUMN handle_note VARCHAR(2000);

CREATE INDEX idx_assets_private_owner ON saas_assets (tenant_id, member_id, id);
CREATE INDEX idx_after_sales_order_item ON saas_after_sales (tenant_id, order_item_id);
CREATE UNIQUE INDEX uk_subscription_invoice_payment_ref
  ON saas_subscription_invoices (payment_channel, payment_reference);
