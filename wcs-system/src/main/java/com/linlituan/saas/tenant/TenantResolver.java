package com.linlituan.saas.tenant;

import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/** Resolves the storefront tenant from trusted entry hints without asking a customer to know an internal code. */
@Service
public class TenantResolver {
    private static final Set<String> RESERVED_SUBDOMAINS = Set.of(
            "www", "api", "admin", "app", "shop", "mobile", "static", "assets", "cdn");

    private final TenantService tenants;
    private final TenantWechatConfigRepository wechatConfigs;

    public TenantResolver(TenantService tenants, TenantWechatConfigRepository wechatConfigs) {
        this.tenants = tenants;
        this.wechatConfigs = wechatConfigs;
    }

    public Tenant resolve(String explicitCode, String scene, String host, String appId, String defaultCode) {
        String code = normalize(explicitCode);
        if (code == null) code = tenantFromScene(scene);
        if (code == null) code = tenantFromHost(host);
        if (code != null) return tenants.requireByCode(code);

        String normalizedAppId = normalize(appId);
        if (normalizedAppId != null) {
            Tenant tenant = wechatConfigs.findFirstByAppIdOrderByTenantIdAsc(normalizedAppId)
                    .map(TenantWechatConfig::getTenantId)
                    .map(tenants::requireById)
                    .orElse(null);
            if (tenant != null) return tenant;
        }

        String fallback = normalize(defaultCode);
        if (fallback != null) return tenants.requireByCode(fallback);
        throw new ApiException(HttpStatus.BAD_REQUEST, "TENANT_REQUIRED",
                "无法识别当前商户，请从商户入口或小程序码进入");
    }

    String tenantFromScene(String scene) {
        String value = normalize(scene);
        if (value == null) return null;
        try { value = URLDecoder.decode(value, StandardCharsets.UTF_8); }
        catch (IllegalArgumentException ignored) { /* keep original scene */ }
        String candidate = value;
        for (String part : value.split("[&,;]")) {
            int separator = part.indexOf('=');
            if (separator > 0) {
                String key = part.substring(0, separator).trim().toLowerCase(Locale.ROOT);
                if (!Set.of("tenant", "tenantcode", "tenant_code", "t").contains(key)) continue;
                candidate = part.substring(separator + 1);
                break;
            }
            if (part.startsWith("tenant:")) candidate = part.substring("tenant:".length());
        }
        return normalize(candidate);
    }

    String tenantFromHost(String host) {
        String value = normalize(host);
        if (value == null) return null;
        int comma = value.indexOf(',');
        if (comma >= 0) value = value.substring(0, comma).trim();
        int colon = value.lastIndexOf(':');
        if (colon > 0) value = value.substring(0, colon);
        String[] labels = value.split("\\.");
        if (labels.length < 3 || RESERVED_SUBDOMAINS.contains(labels[0].toLowerCase(Locale.ROOT))) return null;
        String candidate = labels[0];
        return candidate.matches("[A-Za-z0-9][A-Za-z0-9-]{1,62}") ? candidate : null;
    }

    private String normalize(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
