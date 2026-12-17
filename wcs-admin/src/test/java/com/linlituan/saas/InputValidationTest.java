package com.linlituan.saas;

import com.linlituan.saas.auth.PasswordPolicy;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.MemberOrderDtos;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputValidationTest {
    private final jakarta.validation.Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void passwordPolicyRejectsValuesBcryptWouldSilentlyTruncate() {
        String chineseOverflow = "密".repeat(25);
        assertTrue(chineseOverflow.getBytes(StandardCharsets.UTF_8).length > PasswordPolicy.MAX_BCRYPT_BYTES);
        assertFalse(PasswordPolicy.fitsBcrypt(chineseOverflow));
        ApiException overflow = assertThrows(ApiException.class,
                () -> PasswordPolicy.requireStrong(chineseOverflow));
        assertEquals("PASSWORD_TOO_LONG", overflow.getCode());

        ApiException shortPassword = assertThrows(ApiException.class,
                () -> PasswordPolicy.requireStrong("1234567"));
        assertEquals("PASSWORD_TOO_SHORT", shortPassword.getCode());
        PasswordPolicy.requireStrong("社区好物-2026");
    }

    @Test
    void orderPayloadRejectsMissingProductsAndUnboundedQuantities() {
        var missingProduct = new MemberOrderDtos.CreateRequest(
                List.of(new MemberOrderDtos.ItemRequest(null, null, 1)), null, null, null,
                "PICKUP", null, null, null);
        assertTrue(validator.validate(missingProduct).stream()
                .anyMatch(error -> error.getPropertyPath().toString().contains("productId")));

        var hugeQuantity = new MemberOrderDtos.CreateRequest(
                List.of(new MemberOrderDtos.ItemRequest(1L, null, 1000)), null, null, null,
                "PICKUP", null, null, null);
        assertTrue(validator.validate(hugeQuantity).stream()
                .anyMatch(error -> error.getPropertyPath().toString().contains("quantity")));

        var nullItem = new MemberOrderDtos.CreateRequest(
                Arrays.asList((MemberOrderDtos.ItemRequest) null), null, null, null,
                "PICKUP", null, null, null);
        assertFalse(validator.validate(nullItem).isEmpty());
    }
}
