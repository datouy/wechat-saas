package com.linlituan.saas.tenant;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface TenantWechatConfigRepository extends JpaRepository<TenantWechatConfig, Long> {
    Optional<TenantWechatConfig> findByTenantId(Long tenantId);
    Optional<TenantWechatConfig> findByMchId(String mchId);
    Optional<TenantWechatConfig> findFirstByAppIdOrderByTenantIdAsc(String appId);
    List<TenantWechatConfig> findByPublicKeyId(String publicKeyId);

    // Native queries intentionally bypass the tenant Hibernate filter: credential ownership is
    // global, and checking only the current tenant would allow the same AppID/MchID to be bound twice.
    @org.springframework.data.jpa.repository.Query(value = "select count(*) from saas_tenant_wechat_configs "
            + "where app_id = :appId and id <> :id", nativeQuery = true)
    long countOtherByAppId(@org.springframework.data.repository.query.Param("appId") String appId,
                           @org.springframework.data.repository.query.Param("id") Long id);

    @org.springframework.data.jpa.repository.Query(value = "select count(*) from saas_tenant_wechat_configs "
            + "where mch_id = :mchId and id <> :id", nativeQuery = true)
    long countOtherByMchId(@org.springframework.data.repository.query.Param("mchId") String mchId,
                           @org.springframework.data.repository.query.Param("id") Long id);
}
