ALTER TABLE saas_orders ADD COLUMN refund_processing_amount_cent BIGINT NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX uk_refunds_tenant_refund_no ON saas_order_refunds (tenant_id, refund_no);
