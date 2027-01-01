package com.linlituan.saas.security;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class SecretCipherService {
    private static final String LEGACY_PREFIX = "enc:v1:";
    private static final String VERSIONED_PREFIX = "enc:v2:";
    private static final String SENSITIVE_PREFIX = "pii:v1:";
    private static final Pattern KEY_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private final Map<String, SecretKeySpec> keys;
    private final SecretKeySpec legacyKey;
    private final String activeKeyId;
    private final SecureRandom random = new SecureRandom();

    public SecretCipherService(Environment environment) {
        String legacySecret = environment.getProperty("app.security.secret-encryption-key");
        this.legacyKey = key(legacySecret);
        Map<String, String> configured = Binder.get(environment)
                .bind("app.security.key-ring", Bindable.mapOf(String.class, String.class))
                .orElse(Map.of());
        Map<String, SecretKeySpec> ring = new LinkedHashMap<>();
        configured.forEach((id, secret) -> {
            requireKeyId(id);
            if (secret == null || secret.isBlank()) return;
            ring.put(id, key(secret));
        });
        String requestedActive = environment.getProperty("app.security.active-key-id", "legacy");
        requireKeyId(requestedActive);
        if (ring.isEmpty()) ring.put(requestedActive, legacyKey);
        if (!ring.containsKey(requestedActive)) {
            throw new IllegalStateException("app.security.key-ring does not contain active-key-id " + requestedActive);
        }
        this.keys = Map.copyOf(ring);
        this.activeKeyId = requestedActive;
        SensitiveFieldCipher.configure(this);
    }

    public String activeKeyId() { return activeKeyId; }

    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) return plaintext;
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, keys.get(activeKeyId), new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return VERSIONED_PREFIX + activeKeyId + ":" + Base64.getEncoder().encodeToString(combined);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to encrypt secret", ex);
        }
    }

    public String decrypt(String ciphertext) {
        if (ciphertext == null || ciphertext.isBlank()) return ciphertext;
        try {
            if (ciphertext.startsWith(LEGACY_PREFIX)) {
                return decrypt(ciphertext.substring(LEGACY_PREFIX.length()), legacyKey);
            }
            if (ciphertext.startsWith(VERSIONED_PREFIX)) {
                String payload = ciphertext.substring(VERSIONED_PREFIX.length());
                int separator = payload.indexOf(':');
                if (separator <= 0) throw new IllegalArgumentException("missing key id");
                String keyId = payload.substring(0, separator);
                SecretKeySpec key = keys.get(keyId);
                if (key == null) throw new IllegalStateException("encryption key is not configured: " + keyId);
                return decrypt(payload.substring(separator + 1), key);
            }
            // Very old rows may still contain plaintext. They are accepted only so rotation can migrate them.
            return ciphertext;
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to decrypt secret", ex);
        }
    }

    public boolean needsRewrap(String ciphertext) {
        if (ciphertext == null || ciphertext.isBlank()) return false;
        return !ciphertext.startsWith(VERSIONED_PREFIX + activeKeyId + ":");
    }

    public String rewrap(String ciphertext) {
        return needsRewrap(ciphertext) ? encrypt(decrypt(ciphertext)) : ciphertext;
    }

    public String encryptSensitive(String plaintext) {
        if (plaintext == null || plaintext.isBlank()) return plaintext;
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, keys.get(activeKeyId), new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return SENSITIVE_PREFIX + activeKeyId + ":" + Base64.getEncoder().encodeToString(combined);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to encrypt sensitive field", ex);
        }
    }

    public String decryptSensitive(String value) {
        if (value == null || value.isBlank()) return value;
        if (!value.startsWith(SENSITIVE_PREFIX)) return value;
        try {
            String payload = value.substring(SENSITIVE_PREFIX.length());
            int separator = payload.indexOf(':');
            if (separator <= 0) throw new IllegalArgumentException("missing sensitive key id");
            String keyId = payload.substring(0, separator);
            SecretKeySpec key = keys.get(keyId);
            if (key == null) throw new IllegalStateException("sensitive encryption key is not configured: " + keyId);
            return decrypt(payload.substring(separator + 1), key);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to decrypt sensitive field", ex);
        }
    }

    private String decrypt(String encoded, SecretKeySpec key) throws Exception {
        byte[] combined = Base64.getDecoder().decode(encoded);
        if (combined.length <= IV_BYTES) throw new IllegalArgumentException("invalid ciphertext");
        byte[] iv = java.util.Arrays.copyOfRange(combined, 0, IV_BYTES);
        byte[] encrypted = java.util.Arrays.copyOfRange(combined, IV_BYTES, combined.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    private SecretKeySpec key(String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("secret encryption keys must be at least 32 bytes");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(digest, "AES");
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to initialize secret cipher", ex);
        }
    }

    private void requireKeyId(String id) {
        if (id == null || !KEY_ID.matcher(id).matches()) {
            throw new IllegalStateException("secret encryption key id must match [A-Za-z0-9._-]{1,64}");
        }
    }
}
