package com.linlituan.saas;

import com.linlituan.saas.content.FileSignatureValidator;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class FileSignatureValidatorTest {
    @Test
    void recognizesOnlySupportedBinarySignatures() {
        assertEquals("image/jpeg", FileSignatureValidator.detect(new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0}));
        assertEquals("image/png", FileSignatureValidator.detect(new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}));
        assertEquals("image/gif", FileSignatureValidator.detect("GIF89a".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("image/webp", FileSignatureValidator.detect("RIFF0000WEBP".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("application/pdf", FileSignatureValidator.detect("%PDF-1.7".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void rejectsRenamedTextAndUnknownBinaryData() {
        assertNull(FileSignatureValidator.detect("<svg></svg>".getBytes(StandardCharsets.UTF_8)));
        assertNull(FileSignatureValidator.detect(new byte[]{0, 1, 2, 3, 4, 5}));
    }
}
