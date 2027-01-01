package com.linlituan.saas.security;

/** Static bridge used by JPA converters and one-time data encryption. */
public final class SensitiveFieldCipher {
    private static volatile SecretCipherService cipher;

    private SensitiveFieldCipher() { }

    static void configure(SecretCipherService service) {
        cipher = service;
    }

    public static String encrypt(String value) {
        SecretCipherService current = cipher;
        if (current == null) throw new IllegalStateException("Sensitive field cipher is not initialized");
        return current.encryptSensitive(value);
    }

    public static String decrypt(String value) {
        SecretCipherService current = cipher;
        if (current == null) throw new IllegalStateException("Sensitive field cipher is not initialized");
        return current.decryptSensitive(value);
    }
}
