package com.linlituan.saas.security;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.auth.UserAccount;
import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class PermissionService {
    public static final Map<String, String> CATALOG;
    private static final Map<String, Set<String>> DEFAULT_ROLE_PERMISSIONS;

    static {
        Map<String, String> catalog = new LinkedHashMap<>();
        catalog.put("dashboard.view", "经营总览");
        catalog.put("product.manage", "商品与库存");
        catalog.put("order.manage", "订单管理");
        catalog.put("order.fulfill", "订单履约");
        catalog.put("verify.pickup", "自提核销");
        catalog.put("member.manage", "会员管理");
        catalog.put("marketing.manage", "营销与会员运营");
        catalog.put("storefront.manage", "店铺装修");
        catalog.put("community.manage", "社区与团长运营");
        catalog.put("community.fulfill", "社区履约");
        catalog.put("finance.manage", "财务与提现");
        catalog.put("analytics.view", "经营分析");
        catalog.put("staff.manage", "员工与权限");
        catalog.put("audit.view", "审计日志");
        catalog.put("settings.manage", "租户设置");
        catalog.put("wechat.manage", "微信能力");
        catalog.put("store.manage", "门店与仓库");
        CATALOG = Map.copyOf(catalog);
        DEFAULT_ROLE_PERMISSIONS = Map.of(
                "MANAGER", Set.of("dashboard.view", "product.manage", "order.manage", "order.fulfill",
                        "verify.pickup", "member.manage", "marketing.manage", "storefront.manage",
                        "community.manage", "community.fulfill", "analytics.view", "settings.manage",
                        "wechat.manage", "store.manage"),
                "FULFILLMENT", Set.of("dashboard.view", "order.fulfill", "verify.pickup",
                        "community.fulfill", "store.manage")
        );
    }

    private final UserAccountRepository users;
    private final ObjectMapper objectMapper;

    public PermissionService(UserAccountRepository users, ObjectMapper objectMapper) {
        this.users = users;
        this.objectMapper = objectMapper;
    }

    public void requireAny(TenantContext.Context context, String... permissions) {
        if (context == null || "MEMBER".equals(context.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "无权执行该操作");
        }
        if ("PLATFORM_ADMIN".equals(context.role())) return;
        UserAccount user = users.findByIdAndTenantId(context.userId(), context.tenantId())
                .filter(item -> "ACTIVE".equals(item.getStatus()))
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "账号不可用"));
        if (!hasPermission(user, permissions)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "PERMISSION_DENIED", "缺少所需操作权限");
        }
    }

    public Long currentStoreId(Long tenantId, Long userId, String role) {
        if ("OWNER".equals(role) || "PLATFORM_ADMIN".equals(role)) return null;
        return users.findByIdAndTenantId(userId, tenantId).map(UserAccount::getStoreId).orElse(null);
    }

    public boolean hasPermission(UserAccount user, String... permissions) {
        if ("OWNER".equals(user.getRole())) return true;
        Set<String> granted = permissions(user);
        for (String permission : permissions) {
            if (granted.contains(permission)) return true;
        }
        return false;
    }

    public Set<String> permissions(UserAccount user) {
        if ("OWNER".equals(user.getRole())) return CATALOG.keySet();
        if (user.getPermissionsJson() != null && !user.getPermissionsJson().isBlank()) {
            try {
                List<String> values = objectMapper.readValue(user.getPermissionsJson(), new TypeReference<>() {});
                return Set.copyOf(values.stream().filter(CATALOG::containsKey).toList());
            } catch (Exception ignored) {
            }
        }
        return DEFAULT_ROLE_PERMISSIONS.getOrDefault(user.getRole(), Set.of());
    }

    public Map<String, String> catalog() {
        return CATALOG;
    }
}
