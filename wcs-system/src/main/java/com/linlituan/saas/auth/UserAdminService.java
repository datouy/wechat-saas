package com.linlituan.saas.auth;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.TenantContext;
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

    public UserAdminService(UserAccountRepository users, PasswordEncoder passwordEncoder, AuditService audit) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    public List<UserAdminDtos.View> list(Long tenantId) {
        return users.findByTenantIdOrderByCreatedAtAsc(tenantId).stream()
                .filter(user -> TENANT_ROLES.contains(user.getRole()))
                .map(UserAdminDtos.View::from)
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
        UserAccount user = new UserAccount();
        user.setTenantId(tenantId);
        user.setUsername(username);
        user.setDisplayName(displayName);
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        users.save(user);
        audit.record("user.create", "user", String.valueOf(user.getId()),
                Map.of("username", username, "role", role));
        return UserAdminDtos.View.from(user);
    }

    @Transactional
    public UserAdminDtos.View update(Long tenantId, Long id, UserAdminDtos.UpdateRequest request) {
        UserAccount target = requireTenantUser(tenantId, id);
        Long currentUserId = TenantContext.require().userId();
        String nextDisplayName = request.displayName() == null ? target.getDisplayName() : trim(request.displayName());
        String nextRole = request.role() == null ? target.getRole() : normalizeRole(request.role());
        String nextStatus = request.status() == null ? target.getStatus() : normalizeStatus(request.status());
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
        users.save(target);
        audit.record("user.update", "user", String.valueOf(id),
                Map.of("role", nextRole, "status", nextStatus));
        return UserAdminDtos.View.from(target);
    }

    @Transactional
    public void resetPassword(Long tenantId, Long id, UserAdminDtos.PasswordResetRequest request) {
        UserAccount target = requireTenantUser(tenantId, id);
        validatePassword(request.password());
        target.setPasswordHash(passwordEncoder.encode(request.password()));
        users.save(target);
        audit.record("user.password.reset", "user", String.valueOf(id), Map.of("username", target.getUsername()));
    }

    private UserAccount requireTenantUser(Long tenantId, Long id) {
        return users.findByIdAndTenantId(id, tenantId)
                .filter(user -> TENANT_ROLES.contains(user.getRole()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "账号不存在"));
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
}
