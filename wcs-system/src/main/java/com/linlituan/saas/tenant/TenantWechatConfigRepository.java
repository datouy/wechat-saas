package com.linlituan.saas.tenant;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface TenantWechatConfigRepository extends JpaRepository<TenantWechatConfig, Long> {
    Optional<TenantWechatConfig> findByTenantId(Long tenantId);
    Optional<TenantWechatConfig> findByMchId(String mchId);
    Optional<TenantWechatConfig> findFirstByAppIdOrderByTenantIdAsc(String appId);
    List<TenantWechatConfig> findByPublicKeyId(String publicKeyId);
}
