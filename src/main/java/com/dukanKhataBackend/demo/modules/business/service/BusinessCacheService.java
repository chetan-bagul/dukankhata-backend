
package com.dukanKhataBackend.demo.modules.business.service;

import com.dukanKhataBackend.demo.config.CacheNames;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.modules.business.dto.response.BusinessResponse;
import com.dukanKhataBackend.demo.modules.business.entity.Business;
import com.dukanKhataBackend.demo.modules.business.mapper.BusinessMapper;
import com.dukanKhataBackend.demo.modules.business.repository.BusinessRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class BusinessCacheService {

    private final BusinessRepository businessRepository;
    private final BusinessMapper businessMapper;

    // 1. Retrieve and cache owner's business list
    @Cacheable(
            value = CacheNames.BUSINESSES,
            key = "'owner:' + #p0"
    )
    public List<BusinessResponse> getBusinesses(Long ownerId) {

        log.debug(
                "Business list cache miss for owner ID: {}",
                ownerId
        );

        return businessRepository
                .findAllByOwnerIdOrderByCreatedAtDesc(ownerId)
                .stream()
                .map(businessMapper::toResponse)
                .toList();
    }

    // 2. Retrieve and cache individual business details
    @Cacheable(
            value = CacheNames.BUSINESS_DETAILS,
            key = "'owner:' + #p0 + ':business:' + #p1"
    )
    public BusinessResponse getBusinessDetails(
            Long ownerId,
            Long businessId) {

        log.debug(
                "Business details cache miss. Owner ID: {}, Business ID: {}",
                ownerId,
                businessId
        );

        Business business = businessRepository
                .findByIdAndOwnerId(businessId, ownerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Business not found"
                        )
                );

        return businessMapper.toResponse(business);
    }

    // 3. Remove owner's cached business list
    @CacheEvict(
            value = CacheNames.BUSINESSES,
            key = "'owner:' + #p0"
    )
    public void evictBusinessList(Long ownerId) {

        log.debug(
                "Business list cache eviction requested for owner ID: {}",
                ownerId
        );
    }

    // 4. Remove specific cached business details
    @CacheEvict(
            value = CacheNames.BUSINESS_DETAILS,
            key = "'owner:' + #p0 + ':business:' + #p1"
    )
    public void evictBusinessDetails(
            Long ownerId,
            Long businessId) {

        log.debug(
                "Business details cache eviction requested. Owner ID: {}, Business ID: {}",
                ownerId,
                businessId
        );
    }

    // 5. Remove both business list and business details
    @Caching(
            evict = {
                    @CacheEvict(
                            value = CacheNames.BUSINESSES,
                            key = "'owner:' + #p0"
                    ),
                    @CacheEvict(
                            value = CacheNames.BUSINESS_DETAILS,
                            key = "'owner:' + #p0 + ':business:' + #p1"
                    )
            }
    )
    public void evictBusinessCaches(
            Long ownerId,
            Long businessId) {

        log.debug(
                "Business cache eviction requested. Owner ID: {}, Business ID: {}",
                ownerId,
                businessId
        );
    }
}
