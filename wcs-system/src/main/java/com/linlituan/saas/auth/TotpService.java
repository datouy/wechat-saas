package com.linlituan.saas.auth;

import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

@Service
public class TotpService {
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private final SecureRandom random = new SecureRandom();

    public String newSecret() {
        byte[] bytes = new byte[20];
        random.nextBytes(bytes);
        return base32(bytes);
    }

    public boolean verify(String secret, String code, long epochSecond) {
        if (secret == null || code == null || !code.matches("\\d{6}")) return false;
        long counter = epochSecond / 30;
        byte[] expected = code.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        boolean valid = false;
        for (long offset = -1; offset <= 1; offset++) {
            byte[] candidate = generate(secret, counter + offset).getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            valid |= MessageDigest.isEqual(expected, candidate);
        }
        return valid;
    }

    public String generate(String secret, long counter) {
        try {
            byte[] key = unbase32(secret);
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ((hash[offset] & 0x7f) << 24)
                    | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8)
                    | (hash[offset + 3] & 0xff);
            return String.format("%06d", binary % 1_000_000);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to calculate TOTP", ex);
        }
    }

    private String base32(byte[] data) {
        StringBuilder out = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0, bits = 0;
        for (byte value : data) {
            buffer = (buffer << 8) | (value & 0xff);
            bits += 8;
            while (bits >= 5) {
                out.append(ALPHABET.charAt((buffer >> (bits - 5)) & 31));
                bits -= 5;
            }
        }
        if (bits > 0) out.append(ALPHABET.charAt((buffer << (5 - bits)) & 31));
        return out.toString();
    }

    private byte[] unbase32(String value) {
        int buffer = 0, bits = 0;
        byte[] out = new byte[value.length() * 5 / 8];
        int index = 0;
        for (char raw : value.toUpperCase().toCharArray()) {
            if (raw == '=') continue;
            int digit = ALPHABET.indexOf(raw);
            if (digit < 0) throw new IllegalArgumentException("Invalid TOTP secret");
            buffer = (buffer << 5) | digit;
            bits += 5;
            if (bits >= 8) {
                out[index++] = (byte) ((buffer >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return java.util.Arrays.copyOf(out, index);
    }
}
