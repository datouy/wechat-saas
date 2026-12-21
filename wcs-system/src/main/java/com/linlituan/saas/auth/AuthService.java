package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.AccessStateCache;
import com.linlituan.saas.security.JwtService;
import com.linlituan.saas.security.PermissionService;
import com.linlituan.saas.security.SecretCipherService;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import com.linlituan.saas.tenant.TenantService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class AuthService {
    private static final String ADMIN = "ADMIN";
    private final TenantRepository tenants;
    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TenantService tenantService;
    private final PermissionService permissions;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptGuard loginGuard;
    private final SecretCipherService cipher;
    private final TotpService totp;
    private final AccessStateCache accessCache;

    public AuthService(TenantRepository tenants, UserAccountRepository users,
                       PasswordEncoder passwordEncoder, JwtService jwtService, TenantService tenantService,
                       PermissionService permissions, RefreshTokenService refreshTokens,
                       LoginAttemptGuard loginGuard, SecretCipherService cipher, TotpService totp,
                       AccessStateCache accessCache) {
        this.tenants = tenants;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tenantService = tenantService;
        this.permissions = permissions;
        this.refreshTokens = refreshTokens;
        this.loginGuard = loginGuard;
        this.cipher = cipher;
        this.totp = totp;
        this.accessCache = accessCache;
    }

    @Transactional
    public AuthDtos.LoginResponse login(AuthDtos.LoginRequest request, String clientAddress) {
        return login(request, ClientDeviceDescriptor.of(clientAddress, null));
    }

    @Transactional
    public AuthDtos.LoginResponse login(AuthDtos.LoginRequest request, ClientDeviceDescriptor device) {
        String accountKey = accountKey(request.tenantCode(), request.username());
        String addressKey = "ip:" + (device == null || device.ipAddress() == null ? "unknown" : device.ipAddress());
        loginGuard.assertAllowed(accountKey, 5, Duration.ofMinutes(15));
        loginGuard.assertAllowed(addressKey, 25, Duration.ofMinutes(10));
        if (!PasswordPolicy.fitsBcrypt(request.password())) throw invalidCredentials();
        Tenant tenant;
        try {
            tenant = tenantService.requireByCode(request.tenantCode().trim());
        } catch (ApiException ex) {
            loginGuard.failure(addressKey, 25, Duration.ofMinutes(10));
            throw invalidCredentials();
        }
        UserAccount user = users.findByTenantIdAndUsername(tenant.getId(), request.username().trim())
                .orElseThrow(() -> {
                    loginGuard.failure(accountKey, 5, Duration.ofMinutes(15));
                    loginGuard.failure(addressKey, 25, Duration.ofMinutes(10));
                    return invalidCredentials();
                });
        if (!"ACTIVE".equals(user.getStatus()) || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginGuard.failure(accountKey, 5, Duration.ofMinutes(15));
            loginGuard.failure(addressKey, 25, Duration.ofMinutes(10));
            throw invalidCredentials();
        }
        if (Boolean.TRUE.equals(user.getMfaEnabled())) {
            String secret = cipher.decrypt(user.getMfaSecretCipher());
            if (request.mfaCode() == null || request.mfaCode().isBlank()) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "MFA_REQUIRED", "请输入动态验证码");
            }
            if (!totp.verify(secret, request.mfaCode().trim(), Instant.now().getEpochSecond())) {
                loginGuard.failure(accountKey, 5, Duration.ofMinutes(15));
                throw new ApiException(HttpStatus.UNAUTHORIZED, "MFA_INVALID", "动态验证码错误");
            }
        }
        loginGuard.success(accountKey);
        long version = version(user);
        RefreshTokenService.Issued refresh = refreshTokens.issue(ADMIN, user.getId(), user.getTenantId(), version,
                device == null ? ClientDeviceDescriptor.unknown() : device);
        String access = jwtService.issue(user.getId(), user.getTenantId(), user.getUsername(), user.getRole(),
                version, refresh.sessionId());
        return new AuthDtos.LoginResponse(access, refresh.refreshToken(), jwtService.accessExpirationSeconds(),
                toView(user), tenantView(tenant), Boolean.TRUE.equals(user.getMfaEnabled()));
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthDtos.RefreshResponse refresh(String refreshToken) {
        RefreshTokenService.Rotated rotated = refreshTokens.rotate(refreshToken, principal -> {
            if (!ADMIN.equals(principal.type())) return false;
            UserAccount user = users.findByIdAndTenantId(principal.id(), principal.tenantId()).orElse(null);
            return user != null && "ACTIVE".equals(user.getStatus()) && version(user) == principal.tokenVersion();
        });
        UserAccount user = users.findByIdAndTenantId(rotated.principal().id(), rotated.principal().tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "REFRESH_INVALID", "登录状态已失效，请重新登录"));
        String access = jwtService.issue(user.getId(), user.getTenantId(), user.getUsername(), user.getRole(),
                version(user), rotated.sessionId());
        return new AuthDtos.RefreshResponse(access, rotated.refreshToken(), jwtService.accessExpirationSeconds());
    }

    public void logout(String refreshToken) {
        refreshTokens.revoke(refreshToken);
    }

    public List<AuthDtos.SessionView> sessions(String currentRefreshToken) {
        TenantContext.Context context = TenantContext.require();
        UserAccount user = users.findByIdAndTenantId(context.userId(), context.tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_UNAVAILABLE", "账号不存在"));
        Long currentId = refreshTokens.currentSessionId(ADMIN, user.getId(), user.getTenantId(), currentRefreshToken);
        return refreshTokens.activeSessions(ADMIN, user.getId(), user.getTenantId()).stream()
                .map(session -> new AuthDtos.SessionView(session.getId(),
                        session.getClientLabel() == null || session.getClientLabel().isBlank()
                                ? "未知设备" : session.getClientLabel(),
                        session.getIpAddress(), session.getCreatedAt(),
                        session.getLastUsedAt() == null ? session.getCreatedAt() : session.getLastUsedAt(),
                        session.getExpiresAt(), session.getId().equals(currentId)))
                .toList();
    }

    public void revokeSession(Long sessionId) {
        TenantContext.Context context = TenantContext.require();
        refreshTokens.revokeSession(ADMIN, context.userId(), context.tenantId(), sessionId);
    }

    public AuthDtos.RevokedSessions revokeOtherSessions(String currentRefreshToken) {
        TenantContext.Context context = TenantContext.require();
        Long currentId = refreshTokens.currentSessionId(ADMIN, context.userId(), context.tenantId(), currentRefreshToken);
        return new AuthDtos.RevokedSessions(refreshTokens.revokeOthers(ADMIN, context.userId(), context.tenantId(), currentId));
    }

    @Transactional
    public void changePassword(AuthDtos.ChangePasswordRequest request) {
        TenantContext.Context context = TenantContext.require();
        UserAccount user = users.findByIdAndTenantIdForUpdate(context.userId(), context.tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_UNAVAILABLE", "账号不存在"));
        if (!PasswordPolicy.fitsBcrypt(request.currentPassword())
                || !passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CURRENT_PASSWORD", "当前密码不正确");
        }
        String next = request.newPassword() == null ? "" : request.newPassword();
        PasswordPolicy.requireStrong(next);
        if (passwordEncoder.matches(next, user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_UNCHANGED", "新密码不能与当前密码相同");
        }
        user.setPasswordHash(passwordEncoder.encode(next));
        invalidateSessions(user);
        users.save(user);
    }

    @Transactional
    public AuthDtos.MfaSetupResponse setupMfa() {
        UserAccount user = requirePlatformAdmin();
        if (Boolean.TRUE.equals(user.getMfaEnabled())) {
            throw new ApiException(HttpStatus.CONFLICT, "MFA_ALREADY_ENABLED", "动态验证码已启用");
        }
        String secret = totp.newSecret();
        user.setMfaSecretCipher(cipher.encrypt(secret));
        user.setMfaEnabled(false);
        users.save(user);
        String uri = "otpauth://totp/WechatSaaS%3A" + java.net.URLEncoder.encode(user.getUsername(),
                java.nio.charset.StandardCharsets.UTF_8) + "?secret=" + secret
                + "&issuer=WechatSaaS&algorithm=SHA1&digits=6&period=30";
        return new AuthDtos.MfaSetupResponse(secret, uri);
    }

    @Transactional
    public AuthDtos.MfaStatus enableMfa(String code) {
        UserAccount user = requirePlatformAdminForUpdate();
        String secret = cipher.decrypt(user.getMfaSecretCipher());
        if (secret == null || secret.isBlank()) {
            throw new ApiException(HttpStatus.CONFLICT, "MFA_NOT_SETUP", "请先生成动态验证码密钥");
        }
        if (!totp.verify(secret, code == null ? null : code.trim(), Instant.now().getEpochSecond())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MFA_INVALID", "动态验证码错误");
        }
        user.setMfaEnabled(true);
        users.save(user);
        return new AuthDtos.MfaStatus(true);
    }

    @Transactional
    public AuthDtos.MfaStatus disableMfa(AuthDtos.MfaDisableRequest request) {
        UserAccount user = requirePlatformAdminForUpdate();
        if (!PasswordPolicy.fitsBcrypt(request.password())
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CURRENT_PASSWORD", "当前密码不正确");
        }
        String secret = cipher.decrypt(user.getMfaSecretCipher());
        if (!Boolean.TRUE.equals(user.getMfaEnabled()) || !totp.verify(secret, request.code(),
                Instant.now().getEpochSecond())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MFA_INVALID", "动态验证码错误");
        }
        user.setMfaEnabled(false);
        user.setMfaSecretCipher(null);
        invalidateSessions(user);
        users.save(user);
        return new AuthDtos.MfaStatus(false);
    }

    public AuthDtos.MfaStatus mfaStatus() {
        UserAccount user = requirePlatformAdmin();
        return new AuthDtos.MfaStatus(Boolean.TRUE.equals(user.getMfaEnabled()));
    }

    public AuthDtos.UserView currentUser() {
        TenantContext.Context context = TenantContext.require();
        UserAccount user = users.findByIdAndTenantId(context.userId(), context.tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ACCOUNT_UNAVAILABLE", "账号不存在"));
        return toView(user);
    }

    private UserAccount requirePlatformAdmin() {
        TenantContext.Context context = TenantContext.require();
        return users.findByIdAndTenantId(context.userId(), context.tenantId())
                .filter(user -> "PLATFORM_ADMIN".equals(user.getRole()))
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED", "仅平台管理员可配置动态验证码"));
    }

    private UserAccount requirePlatformAdminForUpdate() {
        TenantContext.Context context = TenantContext.require();
        return users.findByIdAndTenantIdForUpdate(context.userId(), context.tenantId())
                .filter(user -> "PLATFORM_ADMIN".equals(user.getRole()))
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED", "仅平台管理员可配置动态验证码"));
    }

    private void invalidateSessions(UserAccount user) {
        user.setTokenVersion(version(user) + 1);
        refreshTokens.revokeAll(ADMIN, user.getId(), user.getTenantId());
        accessCache.evictUser(user.getTenantId(), user.getId());
    }

    private long version(UserAccount user) {
        return user.getTokenVersion() == null ? 0L : user.getTokenVersion();
    }

    private AuthDtos.UserView toView(UserAccount user) {
        return new AuthDtos.UserView(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole(),
                user.getStoreId(), permissions.permissions(user).stream().sorted().toList());
    }

    private AuthDtos.TenantView tenantView(Tenant tenant) {
        return new AuthDtos.TenantView(tenant.getId(), tenant.getCode(), tenant.getName(), tenant.getStatus());
    }

    private String accountKey(String tenantCode, String username) {
        return "account:" + tenantCode.trim().toLowerCase(Locale.ROOT) + ":" + username.trim().toLowerCase(Locale.ROOT);
    }

    private ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "租户、用户名或密码错误");
    }
}
