package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.JwtService;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.security.PermissionService;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import com.linlituan.saas.tenant.TenantService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final TenantRepository tenants;
    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TenantService tenantService;
    private final PermissionService permissions;

    public AuthService(TenantRepository tenants, UserAccountRepository users,
                       PasswordEncoder passwordEncoder, JwtService jwtService, TenantService tenantService,
                       PermissionService permissions) {
        this.tenants = tenants;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tenantService = tenantService;
        this.permissions = permissions;
    }

    public AuthDtos.LoginResponse login(AuthDtos.LoginRequest request) {
        Tenant tenant;
        try {
            tenant = tenantService.requireByCode(request.tenantCode().trim());
        } catch (ApiException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "租户、用户名或密码错误");
        }
        UserAccount user = users.findByTenantIdAndUsername(tenant.getId(), request.username().trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "租户、用户名或密码错误"));
        if (!"ACTIVE".equals(user.getStatus()) || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "租户、用户名或密码错误");
        }
        String token = jwtService.issue(user.getId(), user.getTenantId(), user.getUsername(), user.getRole());
        return new AuthDtos.LoginResponse(
                token,
                toView(user),
                new AuthDtos.TenantView(tenant.getId(), tenant.getCode(), tenant.getName(), tenant.getStatus())
        );
    }

    public void changePassword(AuthDtos.ChangePasswordRequest request) {
        TenantContext.Context context = TenantContext.require();
        UserAccount user = users.findByIdAndTenantId(context.userId(), context.tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_UNAVAILABLE", "账号不存在"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CURRENT_PASSWORD", "当前密码不正确");
        }
        String next = request.newPassword() == null ? "" : request.newPassword();
        if (next.length() < 8) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_SHORT", "新密码至少 8 位");
        }
        if (passwordEncoder.matches(next, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_UNCHANGED", "新密码不能与当前密码相同");
        }
        user.setPasswordHash(passwordEncoder.encode(next));
        users.save(user);
    }

    public AuthDtos.UserView currentUser() {
        TenantContext.Context context = TenantContext.require();
        UserAccount user = users.findByIdAndTenantId(context.userId(), context.tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_UNAVAILABLE", "账号不存在"));
        return toView(user);
    }

    private AuthDtos.UserView toView(UserAccount user) {
        return new AuthDtos.UserView(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole(),
                user.getStoreId(), permissions.permissions(user).stream().sorted().toList());
    }
}

