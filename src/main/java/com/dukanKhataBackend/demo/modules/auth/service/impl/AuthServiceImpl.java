
package com.dukanKhataBackend.demo.modules.auth.service.impl;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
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
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    private final UserMapper userMapper;


    @Override
    @Transactional
    public UserResponse register(RegisterRequest registerRequest) {

        // Step 1: Normalize user information

        String name = registerRequest.getName().trim();

        String email = registerRequest.getEmail()
                .trim()
                .toLowerCase(Locale.ROOT);

        String password = registerRequest.getPassword();


        // Step 2: Validate BCrypt password length

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {

            throw new BusinessException(
                    "Password must not exceed 72 bytes"
            );
        }


        // Step 3: Check duplicate email

        if (userRepository.existsByEmail(email)) {

            throw new DuplicateResourceException(
                    "Email is already registered"
            );
        }


        // Step 4: Encrypt password using BCrypt hashing

        String passwordHash = passwordEncoder.encode(password);


        // Step 5: Create new owner account

        User user = User.builder()
                .name(name)
                .email(email)
                .passwordHash(passwordHash)
                .role(Role.OWNER)
                .status(UserStatus.ACTIVE)
                .build();


        // Step 6: Save user in PostgreSQL

        User savedUser = userRepository.saveAndFlush(user);


        // Step 7: Convert entity into response DTO

        return userMapper.toResponse(savedUser);
    }
}
