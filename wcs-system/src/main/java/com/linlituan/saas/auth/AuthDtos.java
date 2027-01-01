package com.linlituan.saas.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.time.Instant;

public final class AuthDtos {
    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "请输入租户标识") @Size(max = 64, message = "租户标识过长") String tenantCode,
            @NotBlank(message = "请输入用户名") @Size(max = 64, message = "用户名过长") String username,
            @NotBlank(message = "请输入密码") @Size(max = 64, message = "密码过长") String password,
            @Size(max = 16, message = "动态验证码格式不正确") String mfaCode
    ) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "请输入当前密码") @Size(max = 64) String currentPassword,
            @NotBlank(message = "请输入新密码") @Size(max = 64) String newPassword
    ) {
    }

    public record UserView(Long id, String username, String displayName, String role,
                           Long storeId, List<String> permissions) {
    }

    public record TenantView(Long id, String code, String name, String status) {
    }

    public record LoginResponse(String token, String refreshToken, long expiresIn,
                                UserView user, TenantView tenant, boolean mfaEnabled) {
    }

    public record SessionLoginResponse(String token, long expiresIn,
                                       UserView user, TenantView tenant, boolean mfaEnabled) {
    }

    public record RefreshRequest(@NotBlank(message = "缺少刷新令牌") @Size(max = 512) String refreshToken) { }
    public record LogoutRequest(@Size(max = 512) String refreshToken) { }
    public record RefreshResponse(String token, String refreshToken, long expiresIn) { }
    public record SessionRefreshResponse(String token, long expiresIn) { }
    public record MfaSetupResponse(String secret, String otpauthUri) { }
    public record MfaCodeRequest(@NotBlank(message = "请输入动态验证码")
                                 @Size(max = 16) String code) { }
    public record MfaDisableRequest(@NotBlank(message = "请输入当前密码") @Size(max = 64) String password,
                                    @NotBlank(message = "请输入动态验证码") @Size(max = 16) String code) { }
    public record MfaStatus(boolean enabled) { }
    public record ReauthenticateResponse(String token, String refreshToken, long expiresIn) { }
    public record SessionView(Long id, String deviceLabel, String ipAddress, Instant createdAt,
                              Instant lastActiveAt, Instant expiresAt, boolean current) { }
    public record RevokedSessions(int revoked) { }
}

