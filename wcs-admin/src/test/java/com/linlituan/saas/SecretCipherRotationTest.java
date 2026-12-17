package com.linlituan.saas;

import com.linlituan.saas.security.SecretCipherService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecretCipherRotationTest {
    private static final String LEGACY = "legacy-secret-encryption-key-32-bytes";
    private static final String ACTIVE = "new-secret-encryption-key-that-is-32";

    @Test
    void versionedCiphertextCanBeReadAcrossKeysAndRewrapped() throws Exception {
        SecretCipherService before = new SecretCipherService(environment(Map.of(), "legacy"));
        String oldVersioned = before.encrypt("tenant-api-secret");
        assertEquals("tenant-api-secret", before.decrypt(oldVersioned));

        MockEnvironment environment = environment(Map.of("legacy", LEGACY, "active", ACTIVE), "active");
        SecretCipherService rotating = new SecretCipherService(environment);
        assertEquals("tenant-api-secret", rotating.decrypt(oldVersioned));
        assertEquals("mfa-secret", rotating.decrypt(legacyV1("mfa-secret")));
        String rewrapped = rotating.rewrap(oldVersioned);
        assertTrue(rewrapped.startsWith("enc:v2:active:"));
        assertFalse(rotating.needsRewrap(rewrapped));
        assertEquals("tenant-api-secret", rotating.decrypt(rewrapped));
    }

    @Test
    void blankOptionalRingKeyIsIgnoredUntilItBecomesActive() {
        MockEnvironment environment = environment(Map.of("legacy", LEGACY, "primary", ""), "legacy");
        SecretCipherService cipher = new SecretCipherService(environment);

        assertEquals("legacy", cipher.activeKeyId());
        assertEquals("tenant-api-secret", cipher.decrypt(cipher.encrypt("tenant-api-secret")));
    }

    private MockEnvironment environment(java.util.Map<String, String> ring, String active) {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.security.secret-encryption-key", LEGACY)
                .withProperty("app.security.active-key-id", active);
        ring.forEach((id, value) -> environment.setProperty("app.security.key-ring." + id, value));
        return environment;
    }

    private String legacyV1(String plaintext) throws Exception {
        byte[] iv = "123456789012".getBytes(StandardCharsets.UTF_8);
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(LEGACY.getBytes(StandardCharsets.UTF_8));
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(digest, "AES"), new GCMParameterSpec(128, iv));
        byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
        byte[] combined = new byte[iv.length + encrypted.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
        return "enc:v1:" + Base64.getEncoder().encodeToString(combined);
    }
}
