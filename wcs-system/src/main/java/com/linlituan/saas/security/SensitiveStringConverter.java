package com.linlituan.saas.security;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Transparently encrypts sensitive personal fields while still reading legacy plaintext rows. */
@Converter
public class SensitiveStringConverter implements AttributeConverter<String, String> {
    @Override
    public String convertToDatabaseColumn(String attribute) {
        // Entity attributes are plaintext even when the user typed something that happens to look
        // like our storage prefix. Skipping encryption would store that value verbatim and a later
        // read would try to decrypt attacker-controlled text as authenticated ciphertext.
        if (attribute == null || attribute.isBlank()) return attribute;
        return SensitiveFieldCipher.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank() || !dbData.startsWith("pii:v1:")) return dbData;
        try {
            return SensitiveFieldCipher.decrypt(dbData);
        } catch (IllegalStateException legacyPlaintext) {
            // Legacy rows may legitimately start with this reserved text. Returning the stored
            // value keeps them readable and lets the next write migrate them; real ciphertext can
            // never be exposed because decryption only ever yields plaintext or this exception.
            return dbData;
        }
    }
}
