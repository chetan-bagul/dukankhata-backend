package com.dukanKhataBackend.demo.modules.business.service.impl;

import com.dukanKhataBackend.demo.modules.business.dto.request.CreateBusinessRequest;
import com.dukanKhataBackend.demo.modules.business.dto.request.UpdateBusinessRequest;
import com.dukanKhataBackend.demo.modules.business.dto.response.BusinessResponse;
import com.dukanKhataBackend.demo.modules.business.entity.Business;
import com.dukanKhataBackend.demo.modules.business.mapper.BusinessMapper;
import com.dukanKhataBackend.demo.modules.business.repository.BusinessRepository;
import com.dukanKhataBackend.demo.modules.business.service.BusinessService;
import com.dukanKhataBackend.demo.modules.business.service.BusinessCacheService;

import com.dukanKhataBackend.demo.modules.user.entity.User;
import com.dukanKhataBackend.demo.modules.user.enums.UserStatus;
import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;

import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.security.CurrentUserUtil;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.security.authentication.DisabledException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BusinessServiceImpl implements BusinessService {

    private final BusinessRepository businessRepository;

    private final BusinessMapper businessMapper;

    private final UserRepository userRepository;

    private final BusinessCacheService businessCacheService;


    // 1. Create a new business
    @Override
    @Transactional
    public BusinessResponse createBusiness(
            CreateBusinessRequest request
    ) {

        Long ownerId = getCurrentActiveOwnerId();

        Business business = businessMapper.toEntity(
                request,
                ownerId
        );

        Business savedBusiness =
                businessRepository.saveAndFlush(business);

        // Remove the owner's old business list cache
        businessCacheService.evictBusinessList(ownerId);

        log.info(
                "Business created. Business ID: {}, Owner ID: {}",
                savedBusiness.getId(),
                ownerId
        );

        return businessMapper.toResponse(savedBusiness);
    }


    // 2. Get all businesses of the current owner
    @Override
    public List<BusinessResponse> getAllBusinesses() {

        Long ownerId = getCurrentActiveOwnerId();

        // Retrieve business list using Redis cache
        return businessCacheService.getBusinesses(ownerId);
    }


    // 3. Get a specific business
    @Override
    public BusinessResponse getBusinessById(
            Long businessId
    ) {

        // Verify business ownership before accessing cache
        Business business =
                requireOwnedBusiness(businessId);

        // Retrieve individual business using Redis cache
        return businessCacheService.getBusinessDetails(
                business.getOwnerId(),
                business.getId()
        );
    }


    // 4. Update an existing business
    @Override
    @Transactional
    public BusinessResponse updateBusiness(
            Long businessId,
            UpdateBusinessRequest request
    ) {

        Business business =
                requireOwnedBusiness(businessId);

        businessMapper.updateEntity(
                business,
                request
        );

        Business updatedBusiness =
                businessRepository.saveAndFlush(business);

        // Remove outdated list and individual business caches
        businessCacheService.evictBusinessCaches(
                updatedBusiness.getOwnerId(),
                updatedBusiness.getId()
        );

        log.info(
                "Business updated. Business ID: {}, Owner ID: {}",
                updatedBusiness.getId(),
                updatedBusiness.getOwnerId()
        );

        return businessMapper.toResponse(updatedBusiness);
    }


    // 5. Verify business ownership
    @Override
    public Business requireOwnedBusiness(
            Long businessId
    ) {

        Long ownerId = getCurrentActiveOwnerId();

        return businessRepository
                .findByIdAndOwnerId(businessId, ownerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Business not found"
                        )
                );
    }


    // 6. Validate the current authenticated user
    private Long getCurrentActiveOwnerId() {

        Long userId = CurrentUserUtil.getCurrentUserId();

        User user = userRepository.findById(userId)
                .orElseThrow(() ->
                        new DisabledException(
                                "User account is unavailable"
                        )
                );

        if (user.getStatus() != UserStatus.ACTIVE) {

            throw new DisabledException(
                    "User account is not active"
            );
        }

        return user.getId();
    }
}