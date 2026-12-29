package com.dukanKhataBackend.demo.modules.user.service.impl;

import com.dukanKhataBackend.demo.common.util.CurrentUserUtil;
import com.dukanKhataBackend.demo.modules.user.dto.request.UpdateUserRequest;
import com.dukanKhataBackend.demo.modules.user.dto.response.UserResponse;
import com.dukanKhataBackend.demo.modules.user.entity.User;
import com.dukanKhataBackend.demo.security.OwnerAccess;
import com.dukanKhataBackend.demo.modules.user.enums.UserStatus;
import com.dukanKhataBackend.demo.modules.user.mapper.UserMapper;
import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;
import com.dukanKhataBackend.demo.modules.user.service.UserProfileCacheService;
import com.dukanKhataBackend.demo.modules.user.service.UserService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads and updates the authenticated user's profile. */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    private final UserMapper userMapper;

    private final CurrentUserUtil currentUserUtil;

    private final UserProfileCacheService userProfileCacheService;

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser() {

        User user = getAuthenticatedUser();

        return userProfileCacheService.getProfile(user);
    }

    @Override
    @Transactional
    public UserResponse updateCurrentUser(UpdateUserRequest request) {

        User user = getAuthenticatedUser();

        user.setName(request.getName().trim());

        User updatedUser = userRepository.saveAndFlush(user);

        userProfileCacheService.evictProfile(updatedUser.getId());

        log.info("User profile updated. User ID: {}", updatedUser.getId());

        return userMapper.toResponse(updatedUser);
    }

    private User getAuthenticatedUser() {

        Long userId = currentUserUtil.getCurrentUserId();

        User user =
                userRepository
                        .findById(userId)
                        .orElseThrow(
                                () -> new BadCredentialsException("User account is unavailable"));

        if (user.getStatus() != UserStatus.ACTIVE) {

            throw new BadCredentialsException("User account is unavailable");
        }

        OwnerAccess.requireOwner(user);
        return user;
    }
}
