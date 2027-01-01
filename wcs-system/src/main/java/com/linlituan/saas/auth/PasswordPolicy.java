package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;

/** Central password limits shared by login, password change and employee administration. */
public final class PasswordPolicy {
    public static final int MIN_CHARACTERS = 10;
    public static final int MAX_CHARACTERS = 64;
    public static final int MAX_BCRYPT_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void requireStrong(String password) {
        if (password == null || password.length() < MIN_CHARACTERS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_SHORT", "密码至少 10 位");
        }
        if (password.length() > MAX_CHARACTERS
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_LONG",
                    "密码不能超过 64 个字符，且 UTF-8 编码不超过 72 字节");
        }
        boolean hasLetter = password.codePoints().anyMatch(Character::isLetter);
        boolean hasDigit = password.codePoints().anyMatch(Character::isDigit);
        if (!hasLetter || !hasDigit) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_WEAK", "密码必须同时包含字母和数字");
        }
        String lower = password.toLowerCase(java.util.Locale.ROOT);
        String compact = lower.replaceAll("[^a-z0-9]", "");
        if (java.util.Set.of("123456", "password", "qwerty", "admin888", "abc123").stream()
                .anyMatch(common -> compact.equals(common) || compact.matches(common + "\\d{0,4}"))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_WEAK", "密码包含常见弱口令片段，请更换");
        }
    }

    public static boolean fitsBcrypt(String password) {
        return password != null
                && password.getBytes(StandardCharsets.UTF_8).length <= MAX_BCRYPT_BYTES;
    }
}
