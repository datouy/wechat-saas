-- Order remark visibility, stock restore audit trail, and after-sale refund lifecycle.

ALTER TABLE saas_order_refunds ADD COLUMN restore_stock BOOLEAN NULL;
ALTER TABLE saas_order_refunds ADD COLUMN completed_at TIMESTAMP NULL;
ALTER TABLE saas_after_sales ADD COLUMN refund_no VARCHAR(48) NULL;
ALTER TABLE saas_after_sales ADD COLUMN refund_status VARCHAR(24) NULL;
ALTER TABLE saas_after_sales ADD COLUMN refund_amount_cent BIGINT NOT NULL DEFAULT 0;
ALTER TABLE saas_after_sales ADD COLUMN restore_stock BOOLEAN NULL;

CREATE INDEX idx_after_sales_refund_no ON saas_after_sales (tenant_id, refund_no);
CREATE INDEX idx_refunds_completed_at ON saas_order_refunds (tenant_id, status, completed_at);
