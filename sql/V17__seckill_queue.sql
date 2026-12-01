CREATE TABLE saas_seckill_order_requests (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  activity_id BIGINT NOT NULL,
  request_no VARCHAR(48) NOT NULL,
  idempotency_key VARCHAR(96) NOT NULL,
  product_id BIGINT NOT NULL,
  sku_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  delivery_type VARCHAR(24) NOT NULL,
  pickup_point_id BIGINT NULL,
  address_id BIGINT NULL,
  coupon_id BIGINT NULL,
  remark VARCHAR(200),
  status VARCHAR(24) NOT NULL DEFAULT 'REQUESTED',
  order_id BIGINT NULL,
  error_message VARCHAR(500),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_seckill_request_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_seckill_request_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT fk_seckill_request_activity FOREIGN KEY (activity_id) REFERENCES saas_marketing_activities(id),
  CONSTRAINT uk_seckill_request_no UNIQUE (request_no),
  CONSTRAINT uk_seckill_request_idem UNIQUE (tenant_id, idempotency_key)
);

CREATE INDEX idx_seckill_request_queue ON saas_seckill_order_requests (status, created_at);
CREATE INDEX idx_seckill_request_member ON saas_seckill_order_requests (tenant_id, member_id, activity_id, created_at);
