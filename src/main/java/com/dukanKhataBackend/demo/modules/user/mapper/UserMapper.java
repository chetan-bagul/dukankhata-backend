package com.dukanKhataBackend.demo.modules.user.mapper;

import com.dukanKhataBackend.demo.modules.user.dto.response.UserResponse;
import com.dukanKhataBackend.demo.modules.user.entity.User;

import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserResponse toResponse(User user) {

        return UserResponse.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
