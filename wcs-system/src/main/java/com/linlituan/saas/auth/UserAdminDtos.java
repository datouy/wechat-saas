package com.linlituan.saas.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class UserAdminDtos {
    private UserAdminDtos() {
    }

    public record CreateRequest(
            @NotBlank(message = "请输入用户名") @Size(max = 64) String username,
            @NotBlank(message = "请输入密码") @Size(max = 64) String password,
            @NotBlank(message = "请输入显示名称") @Size(max = 80) String displayName,
            @NotBlank(message = "请选择角色") String role,
            Long storeId,
            List<String> permissions
    ) {
    }

    public record UpdateRequest(String displayName, String role, String status,
                                Long storeId, List<String> permissions) {
    }

    public record PasswordResetRequest(@NotBlank(message = "请输入新密码") @Size(max = 64) String password) {
    }

    public record View(Long id, String username, String displayName, String role, String status,
                       Long storeId, List<String> permissions, Instant createdAt) {
        public static View from(UserAccount user, List<String> permissions) {
            return new View(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole(),
                    user.getStatus(), user.getStoreId(), permissions, user.getCreatedAt());
        }
    }
}
