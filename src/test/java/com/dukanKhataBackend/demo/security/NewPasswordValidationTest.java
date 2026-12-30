package com.dukanKhataBackend.demo.security;

import com.dukanKhataBackend.demo.modules.auth.dto.request.LoginRequest;
import com.dukanKhataBackend.demo.modules.auth.dto.request.RegisterRequest;
import com.dukanKhataBackend.demo.modules.user.dto.request.ChangePasswordRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NewPasswordValidationTest {
    @Test void checkBothFieldsAndAllowLegacyCredentials() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validateValue(LoginRequest.class, "password", "old-pass").isEmpty());
            assertTrue(validator.validateValue(ChangePasswordRequest.class, "currentPassword", "old-pass").isEmpty());
            for (String value : new String[]{null, "", "ab".repeat(3)+"c", "Password12345678",
                    "अआ".repeat(12)+"अ", "🐱🐶".repeat(3)+"🐦"}) {
                assertFalse(validator.validateValue(RegisterRequest.class, "password", value).isEmpty());
                assertFalse(validator.validateValue(ChangePasswordRequest.class, "newPassword", value).isEmpty());
            }
            for (String value : new String[]{"ab".repeat(4), "🐱🐶".repeat(4), "अआ".repeat(12), "🐱🐶".repeat(9)}) {
                assertTrue(validator.validateValue(RegisterRequest.class, "password", value).isEmpty());
                assertTrue(validator.validateValue(ChangePasswordRequest.class, "newPassword", value).isEmpty());
            }
        }
    }
}
