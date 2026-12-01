UPDATE saas_tenant_wechat_configs SET mch_id = NULL WHERE mch_id = '';

CREATE UNIQUE INDEX uk_tenant_wechat_mch_id
  ON saas_tenant_wechat_configs (mch_id);
