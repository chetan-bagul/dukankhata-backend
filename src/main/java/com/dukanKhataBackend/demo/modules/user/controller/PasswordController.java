package com.dukanKhataBackend.demo.modules.user.controller;

import com.dukanKhataBackend.demo.common.response.ApiResponse;
import com.dukanKhataBackend.demo.modules.user.dto.request.ChangePasswordRequest;
import com.dukanKhataBackend.demo.modules.user.service.PasswordChangeService;
import com.dukanKhataBackend.demo.security.AuthRateLimiter;
import com.dukanKhataBackend.demo.security.CurrentUserUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class PasswordController {
    private final PasswordChangeService passwords;
    private final AuthRateLimiter limits;

    @PutMapping("/api/v1/users/me/password")
    public ApiResponse<Void> change(@Valid @RequestBody ChangePasswordRequest body,
                                    HttpServletRequest request) {
        limits.check("password", CurrentUserUtil.getCurrentUserId().toString(), request.getRemoteAddr());
        passwords.change(body);
        // The transactional service has committed. Other devices are denied on their next request.
        SecurityContextHolder.clearContext();
        var session = request.getSession(false);
        if (session != null) session.invalidate();
        return ApiResponse.success("Password changed. Sign in again.", null);
    }
}
