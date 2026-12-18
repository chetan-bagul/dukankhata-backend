package com.dukanKhataBackend.demo.modules.user.service;

import com.dukanKhataBackend.demo.common.cache.CacheNames;
import com.dukanKhataBackend.demo.modules.user.dto.response.UserResponse;
import com.dukanKhataBackend.demo.modules.user.entity.User;
import com.dukanKhataBackend.demo.modules.user.mapper.UserMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserProfileCacheService {

    private final UserMapper userMapper;

    @Cacheable(
            value = CacheNames.USER_PROFILE,
            key = "#p0.id"
    )
    public UserResponse getProfile(User user) {

        log.info(
                "Profile cache miss. User ID: {}",
                user.getId()
        );

        return userMapper.toResponse(user);
    }

    @CacheEvict(
            value = CacheNames.USER_PROFILE,
            key = "#p0"
    )
    public void evictProfile(Long userId) {

        log.info(
                "Profile cache eviction requested. User ID: {}",
                userId
        );
    }
}