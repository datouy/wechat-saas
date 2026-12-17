package com.linlituan.saas.content;

import java.nio.charset.StandardCharsets;
/** Verifies the bytes which are actually uploaded instead of trusting client MIME metadata. */
public final class FileSignatureValidator {
    private FileSignatureValidator() { }

    public static String detect(byte[] header) {
        if (header == null) return null;
        if (startsWith(header, 0xff, 0xd8, 0xff)) return "image/jpeg";
        if (startsWith(header, 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) return "image/png";
        if (header.length >= 6) {
            String gif = new String(header, 0, 6, StandardCharsets.US_ASCII);
            if ("GIF87a".equals(gif) || "GIF89a".equals(gif)) return "image/gif";
        }
        if (header.length >= 12 && startsWith(header, 0x52, 0x49, 0x46, 0x46)
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P') {
            return "image/webp";
        }
        if (startsWith(header, 0x25, 0x50, 0x44, 0x46, 0x2d)) return "application/pdf";
        return null;
    }

    private static boolean startsWith(byte[] value, int... prefix) {
        if (value.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) if ((value[i] & 0xff) != prefix[i]) return false;
        return true;
    }
}
