package com.dukanKhataBackend.demo.modules.user.dto.response;

import com.dukanKhataBackend.demo.modules.user.enums.Role;
import com.dukanKhataBackend.demo.modules.user.enums.UserStatus;

import lombok.Builder;

import java.io.Serializable;
import java.time.Instant;

@Builder
public record UserResponse(

        Long id,

        String name,

        String email,

        Role role,

        UserStatus status,

        Instant createdAt,

        Instant updatedAt

) implements Serializable {
    private static final long serialVersionUID = 1L;
}