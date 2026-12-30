package com.dukanKhataBackend.demo.modules.user.service;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.modules.user.dto.request.ChangePasswordRequest;
import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;
import com.dukanKhataBackend.demo.security.CurrentUserUtil;
import com.dukanKhataBackend.demo.security.OwnerAccess;
import com.dukanKhataBackend.demo.security.NewPasswordPolicy;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PasswordChangeService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final UserProfileCacheService cache;

    @Transactional
    public void change(ChangePasswordRequest request) {
        var principal = CurrentUserUtil.getCurrentPrincipal();
        NewPasswordPolicy.requireValid(request.newPassword());
        if (request.currentPassword().getBytes(StandardCharsets.UTF_8).length > NewPasswordPolicy.MAX_BYTES) {
            throw new BusinessException("Passwords cannot exceed 72 UTF-8 bytes");
        }
        var account = users.lockAccount(principal.userId())
                .orElseThrow(() -> new BadCredentialsException("Authentication required"));
        OwnerAccess.requireOwner(account);
        if (account.getCredentialVersion() != principal.credentialVersion()) {
            throw new BadCredentialsException("Sign in again");
        }
        if (!encoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw new BusinessException("Current password is incorrect");
        }
        if (encoder.matches(request.newPassword(), account.getPasswordHash())) {
            throw new BusinessException("Choose a different password");
        }
        account.setPasswordHash(encoder.encode(request.newPassword()));
        account.setCredentialVersion(Math.incrementExact(account.getCredentialVersion()));
        users.saveAndFlush(account);
        cache.evictProfile(account.getId());
    }
}
