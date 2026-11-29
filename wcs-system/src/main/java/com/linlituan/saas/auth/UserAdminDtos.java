package com.linlituan.saas.auth;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public final class UserAdminDtos {
    private UserAdminDtos() {
    }

    public record CreateRequest(
            @NotBlank(message = "请输入用户名") String username,
            @NotBlank(message = "请输入密码") String password,
            @NotBlank(message = "请输入显示名称") String displayName,
            @NotBlank(message = "请选择角色") String role
    ) {
    }

    public record UpdateRequest(String displayName, String role, String status) {
    }

    public record PasswordResetRequest(@NotBlank(message = "请输入新密码") String password) {
    }

    public record View(Long id, String username, String displayName, String role, String status,
                       Instant createdAt) {
        public static View from(UserAccount user) {
            return new View(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole(),
                    user.getStatus(), user.getCreatedAt());
        }
    }
}
