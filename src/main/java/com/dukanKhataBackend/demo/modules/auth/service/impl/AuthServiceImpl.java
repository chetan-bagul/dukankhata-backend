package com.dukanKhataBackend.demo.modules.auth.service.impl;

import com.dukanKhataBackend.demo.security.NewPasswordPolicy;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.modules.auth.dto.request.RegisterRequest;
import com.dukanKhataBackend.demo.modules.auth.service.AuthService;
import com.dukanKhataBackend.demo.modules.user.dto.response.UserResponse;
import com.dukanKhataBackend.demo.modules.user.entity.User;
import com.dukanKhataBackend.demo.modules.user.enums.Role;
import com.dukanKhataBackend.demo.modules.user.enums.UserStatus;
import com.dukanKhataBackend.demo.modules.user.mapper.UserMapper;
import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Locale;

/** Registers active owners and stores their encoded passwords. */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    private final UserMapper userMapper;

    // No outer transaction or synchronization scope. The lookup ends before BCrypt.
    @Override
    public UserResponse register(RegisterRequest registerRequest) {

        String name = registerRequest.getName().trim();

        String email = registerRequest.getEmail().trim().toLowerCase(Locale.ROOT);

        String password = registerRequest.getPassword();

        NewPasswordPolicy.requireValid(password);

        if (userRepository.existsByEmail(email)) {

            throw new DuplicateResourceException("Email is already registered");
        }

        String passwordHash = passwordEncoder.encode(password);

        User user =
                User.builder()
                        .name(name)
                        .email(email)
                        .passwordHash(passwordHash)
                        .role(Role.OWNER)
                        .status(UserStatus.ACTIVE)
                        .build();

        // Spring Data opens a short transaction for saveAndFlush. The database
        // unique constraint decides concurrent insert races (mapped to HTTP 409).
        User savedUser = userRepository.saveAndFlush(user);

        return userMapper.toResponse(savedUser);
    }
}
