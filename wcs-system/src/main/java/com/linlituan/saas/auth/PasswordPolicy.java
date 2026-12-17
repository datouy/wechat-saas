package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;

/** Central password limits shared by login, password change and employee administration. */
public final class PasswordPolicy {
    public static final int MIN_CHARACTERS = 8;
    public static final int MAX_CHARACTERS = 64;
    public static final int MAX_BCRYPT_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void requireStrong(String password) {
        if (password == null || password.length() < MIN_CHARACTERS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_SHORT", "密码至少 8 位");
        }
        if (password.length() > MAX_CHARACTERS
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_LONG",
                    "密码不能超过 64 个字符，且 UTF-8 编码不超过 72 字节");
        }
    }

    public static boolean fitsBcrypt(String password) {
        return password != null
                && password.getBytes(StandardCharsets.UTF_8).length <= MAX_BCRYPT_BYTES;
    }
}
