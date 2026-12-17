package com.linlituan.saas.auth;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

public final class AuthDtos {
    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "请输入租户标识") String tenantCode,
            @NotBlank(message = "请输入用户名") String username,
            @NotBlank(message = "请输入密码") String password,
            String mfaCode
    ) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "请输入当前密码") String currentPassword,
            @NotBlank(message = "请输入新密码") String newPassword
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

    public record RefreshRequest(@NotBlank(message = "缺少刷新令牌") String refreshToken) { }
    public record LogoutRequest(String refreshToken) { }
    public record RefreshResponse(String token, String refreshToken, long expiresIn) { }
    public record MfaSetupResponse(String secret, String otpauthUri) { }
    public record MfaCodeRequest(@NotBlank(message = "请输入动态验证码") String code) { }
    public record MfaDisableRequest(@NotBlank(message = "请输入当前密码") String password,
                                    @NotBlank(message = "请输入动态验证码") String code) { }
    public record MfaStatus(boolean enabled) { }
    public record ReauthenticateResponse(String token, String refreshToken, long expiresIn) { }
}

