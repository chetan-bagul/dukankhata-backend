package com.dukanKhataBackend.demo.security;

import com.dukanKhataBackend.demo.modules.user.entity.User;
import com.dukanKhataBackend.demo.modules.user.enums.Role;
import com.dukanKhataBackend.demo.modules.user.enums.UserStatus;

import org.springframework.security.access.AccessDeniedException;

public final class OwnerAccess {
    private OwnerAccess() {}

    public static void requireOwner(User user) {
        if (user.getStatus() != UserStatus.ACTIVE || user.getRole() != Role.OWNER) {
            throw new AccessDeniedException("Access denied");
        }
    }
}
