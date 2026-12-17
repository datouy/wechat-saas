CREATE TABLE saas_store_banners (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  title VARCHAR(80),
  image_url VARCHAR(500) NOT NULL,
  link_url VARCHAR(500),
  sort_order INT NOT NULL DEFAULT 0,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_banner_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE TABLE saas_store_pages (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  slug VARCHAR(80) NOT NULL,
  title VARCHAR(120) NOT NULL,
  blocks_json TEXT NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
  published_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_store_page_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id),
  CONSTRAINT uk_store_page_slug UNIQUE (tenant_id, slug)
);

CREATE TABLE saas_content_posts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  tenant_id BIGINT NOT NULL,
  title VARCHAR(120) NOT NULL,
  cover_url VARCHAR(500),
  summary VARCHAR(300),
  content_html TEXT,
  product_ids_json TEXT,
  status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
  published_at TIMESTAMP NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_content_post_tenant FOREIGN KEY (tenant_id) REFERENCES saas_tenants(id)
);

CREATE INDEX idx_store_banners_tenant ON saas_store_banners (tenant_id, enabled, sort_order);
CREATE INDEX idx_content_posts_tenant_status ON saas_content_posts (tenant_id, status, published_at);
