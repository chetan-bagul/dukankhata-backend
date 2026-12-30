package com.dukanKhataBackend.demo.security;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/** Applies only when setting a password. Never rewrite the value passed to BCrypt. */
public final class NewPasswordPolicy {
    private NewPasswordPolicy() {}

    public static final int MIN_CODE_POINTS = 8;
    public static final int MAX_BYTES = 72;

    // Small local starter list, not a comprehensive breach database.
    private static final Set<String> BLOCKED = Set.of(
            "12345678", "123456789", "1234567890", "password", "password1", "password123",
            "qwertyui", "qwerty123", "qwertyuiop", "abcdefgh", "iloveyou", "admin123",
            "123456789012345", "1234567890123456", "12345678901234567890",
            "123456789123456789", "qwertyuiopasdfgh", "qwertyuiopasdfghjkl",
            "password1234567", "password12345678", "password123456789",
            "passwordpassword", "passwordpassword1", "iloveyouiloveyou",
            "dukaankhata1234", "dukaankhata12345", "dukankhata12345",
            "dukaankhata@123", "dukankhata@1234", "dukaankhatapassword");

    public static String violation(String value) {
        if (value == null || value.isBlank()) return "Password is required";
        if (value.length() > MAX_BYTES || value.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return "Password must not exceed 72 UTF-8 bytes";
        }
        if (!StandardCharsets.UTF_8.newEncoder().canEncode(value) || value.indexOf(0) >= 0) {
            return "Password contains an unsupported character";
        }
        if (value.codePointCount(0, value.length()) < MIN_CODE_POINTS) {
            return "Password must contain at least " + MIN_CODE_POINTS + " characters";
        }
        if (BLOCKED.contains(value.strip().toLowerCase(Locale.ROOT))
                || value.codePoints().distinct().limit(2).count() == 1) {
            return "Choose a less predictable password";
        }
        return null;
    }

    public static void requireValid(String value) {
        String error = violation(value);
        if (error != null) throw new BusinessException(error);
    }
}
