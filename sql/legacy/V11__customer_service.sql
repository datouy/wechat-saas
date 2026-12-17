CREATE TABLE saas_service_conversations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  member_id BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
  assigned_user_id BIGINT NULL,
  last_message_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_service_conversation_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_service_conversation_member FOREIGN KEY (member_id) REFERENCES saas_members(id),
  CONSTRAINT uk_service_conversation_member UNIQUE (tenant_id, member_id)
);

CREATE TABLE saas_service_messages (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  conversation_id BIGINT NOT NULL,
  sender_type VARCHAR(24) NOT NULL,
  sender_id BIGINT NULL,
  content VARCHAR(2000) NOT NULL,
  read_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_service_message_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT fk_service_message_conversation FOREIGN KEY (conversation_id) REFERENCES saas_service_conversations(id)
);

CREATE INDEX idx_service_conversations_tenant_status ON saas_service_conversations (tenant_id, status, last_message_at);
CREATE INDEX idx_service_messages_conversation_time ON saas_service_messages (conversation_id, created_at);
