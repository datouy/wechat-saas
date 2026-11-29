package com.linlituan.saas.tenant;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface TenantWechatConfigRepository extends JpaRepository<TenantWechatConfig, Long> {
    Optional<TenantWechatConfig> findByTenantId(Long tenantId);
    List<TenantWechatConfig> findByPublicKeyId(String publicKeyId);
}
