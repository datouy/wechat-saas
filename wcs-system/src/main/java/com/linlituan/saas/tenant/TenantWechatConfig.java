package com.linlituan.saas.tenant;

import org.hibernate.annotations.Filter;


import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "saas_tenant_wechat_configs")
@Getter
@Setter
@NoArgsConstructor
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
public class TenantWechatConfig implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private Long tenantId;
    @Column(length = 64)
    private String appId;
    @Column(length = 1024)
    private String appSecretCipher;
    @Column(length = 64)
    private String mchId;
    @Column(name = "api_v3_key_cipher", length = 1024)
    private String apiV3KeyCipher;
    @Column(columnDefinition = "TEXT")
    private String privateKeyCipher;
    @Column(length = 128)
    private String serialNo;
    @Column(columnDefinition = "TEXT")
    private String publicKeyCipher;
    @Column(length = 128)
    private String publicKeyId;
    @Column(length = 300)
    private String notifyUrl;
    @Column(columnDefinition = "TEXT")
    private String subscribeTemplatesJson = "{}";
    @Column(nullable = false)
    private Boolean mock = true;
    @Column(nullable = false)
    private Boolean paymentEnabled = false;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
