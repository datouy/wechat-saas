package com.linlituan.saas.auth;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.security.PermissionService;
import com.linlituan.saas.tenant.StoreRepository;
import com.linlituan.saas.tenant.TenantRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class UserAdminService {
    private static final Set<String> TENANT_ROLES = Set.of("OWNER", "MANAGER", "FULFILLMENT");
    private static final Set<String> USER_STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final Pattern USERNAME_PATTERN = Pattern.compile("[A-Za-z0-9._-]{3,64}");

    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;
    private final StoreRepository stores;
    private final TenantRepository tenants;
    private final PermissionService permissions;
    private final ObjectMapper objectMapper;
    private final com.linlituan.saas.security.AccessStateCache accessCache;
    private final RefreshTokenService refreshTokens;

    public UserAdminService(UserAccountRepository users, PasswordEncoder passwordEncoder, AuditService audit,
                            StoreRepository stores, TenantRepository tenants,
                            PermissionService permissions, ObjectMapper objectMapper,
                            com.linlituan.saas.security.AccessStateCache accessCache,
                            RefreshTokenService refreshTokens) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.stores = stores;
        this.tenants = tenants;
        this.permissions = permissions;
        this.objectMapper = objectMapper;
        this.accessCache = accessCache;
        this.refreshTokens = refreshTokens;
    }

    public List<UserAdminDtos.View> list(Long tenantId) {
        return users.findByTenantIdOrderByCreatedAtAsc(tenantId).stream()
                .filter(user -> TENANT_ROLES.contains(user.getRole()))
                .map(this::view)
                .toList();
    }

    @Transactional
    public UserAdminDtos.View create(Long tenantId, UserAdminDtos.CreateRequest request) {
        String username = trim(request.username());
        String displayName = trim(request.displayName());
        String role = normalizeRole(request.role());
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "USERNAME_INVALID", "用户名需为 3-64 位字母、数字、点、横线或下划线");
        }
        validatePassword(request.password());
        if (displayName.isBlank() || displayName.length() > 80) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DISPLAY_NAME", "显示名称需为 1-80 个字符");
        }
        if (users.findByTenantIdAndUsername(tenantId, username).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "USERNAME_EXISTS", "用户名已存在");
        }
        // Serialize quota decisions on the tenant row. Counting alone allows two concurrent
        // requests to observe the same remaining slot and both insert successfully.
        var tenant = tenants.findByIdForUpdate(tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "租户不存在"));
        if (users.countByTenantIdAndRoleIn(tenantId, TENANT_ROLES) >= tenant.getMaxStaff()) {
            throw new ApiException(HttpStatus.CONFLICT, "TENANT_QUOTA", "员工数量已达到当前套餐上限");
        }
        UserAccount user = new UserAccount();
        user.setTenantId(tenantId);
        user.setUsername(username);
        user.setDisplayName(displayName);
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setStoreId(validateStore(tenantId, request.storeId()));
        user.setPermissionsJson(writePermissions(request.permissions()));
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        users.save(user);
        audit.record("user.create", "user", String.valueOf(user.getId()),
                Map.of("username", username, "role", role));
        return view(user);
    }

    @Transactional
    public UserAdminDtos.View update(Long tenantId, Long id, UserAdminDtos.UpdateRequest request) {
        UserAccount target = requireTenantUser(tenantId, id);
        Long currentUserId = TenantContext.require().userId();
        String nextDisplayName = request.displayName() == null ? target.getDisplayName() : trim(request.displayName());
        String nextRole = request.role() == null ? target.getRole() : normalizeRole(request.role());
        String nextStatus = request.status() == null ? target.getStatus() : normalizeStatus(request.status());
        Long nextStoreId = request.storeId() == null ? target.getStoreId() : validateStore(tenantId, request.storeId());
        boolean accessChanged = !nextRole.equals(target.getRole()) || !nextStatus.equals(target.getStatus());
        if (nextDisplayName.isBlank() || nextDisplayName.length() > 80) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DISPLAY_NAME", "显示名称需为 1-80 个字符");
        }
        if (currentUserId.equals(target.getId())
                && (!nextRole.equals(target.getRole()) || !nextStatus.equals(target.getStatus()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SELF_ACCOUNT", "不能修改自己的角色或停用自己的账号");
        }
        boolean removesActiveOwner = "OWNER".equals(target.getRole()) && "ACTIVE".equals(target.getStatus())
                && (!"OWNER".equals(nextRole) || !"ACTIVE".equals(nextStatus));
        if (removesActiveOwner && users.countByTenantIdAndRoleAndStatus(tenantId, "OWNER", "ACTIVE") <= 1) {
            throw new ApiException(HttpStatus.CONFLICT, "LAST_OWNER", "租户至少需要保留一名启用中的负责人");
        }
        target.setDisplayName(nextDisplayName);
        target.setRole(nextRole);
        target.setStatus(nextStatus);
        target.setStoreId(nextStoreId);
        if (request.permissions() != null) target.setPermissionsJson(writePermissions(request.permissions()));
        if (accessChanged) invalidateSessions(target);
        users.save(target);
        accessCache.evictUser(tenantId, id);
        audit.record("user.update", "user", String.valueOf(id),
                Map.of("role", nextRole, "status", nextStatus));
        return view(target);
    }

    @Transactional
    public void resetPassword(Long tenantId, Long id, UserAdminDtos.PasswordResetRequest request) {
        UserAccount target = requireTenantUser(tenantId, id);
        validatePassword(request.password());
        target.setPasswordHash(passwordEncoder.encode(request.password()));
        invalidateSessions(target);
        users.save(target);
        audit.record("user.password.reset", "user", String.valueOf(id), Map.of("username", target.getUsername()));
    }

    private UserAccount requireTenantUser(Long tenantId, Long id) {
        return users.findByIdAndTenantId(id, tenantId)
                .filter(user -> TENANT_ROLES.contains(user.getRole()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "账号不存在"));
    }

    private void invalidateSessions(UserAccount user) {
        long current = user.getTokenVersion() == null ? 0L : user.getTokenVersion();
        user.setTokenVersion(current + 1);
        refreshTokens.revokeAll("ADMIN", user.getId());
        accessCache.evictUser(user.getTenantId(), user.getId());
    }

    private String normalizeRole(String value) {
        String role = trim(value).toUpperCase();
        if (!TENANT_ROLES.contains(role)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ROLE_INVALID", "角色必须是 OWNER、MANAGER 或 FULFILLMENT");
        }
        return role;
    }

    private String normalizeStatus(String value) {
        String status = trim(value).toUpperCase();
        if (!USER_STATUSES.contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "STATUS_INVALID", "账号状态无效");
        }
        return status;
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 8) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_SHORT", "密码至少 8 位");
        }
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private Long validateStore(Long tenantId, Long storeId) {
        if (storeId == null) return null;
        return stores.findByIdAndTenantId(storeId, tenantId)
                .filter(store -> Boolean.TRUE.equals(store.getEnabled()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "STORE_NOT_FOUND", "门店不存在或已停用"))
                .getId();
    }

    private String writePermissions(List<String> values) {
        if (values == null) return null;
        List<String> normalized = values.stream().filter(permissions.catalog()::containsKey)
                .distinct().toList();
        try {
            return objectMapper.writeValueAsString(normalized);
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PERMISSION_INVALID", "权限配置无效");
        }
    }

    private UserAdminDtos.View view(UserAccount user) {
        return UserAdminDtos.View.from(user, permissions.permissions(user).stream().sorted().toList());
    }
}
