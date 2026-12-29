package com.dukanKhataBackend.demo.modules.user.dto.request;

import com.dukanKhataBackend.demo.security.NewPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank @Size(max = 72) String currentPassword,
        @NewPassword String newPassword) {
    @Override public String toString() { return "ChangePasswordRequest[redacted]"; }
}
