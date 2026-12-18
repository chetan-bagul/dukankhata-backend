package com.dukanKhataBackend.demo.modules.ingredient.cache;

import com.dukanKhataBackend.demo.common.cache.CacheNames;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientPackageResponse;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;
import com.dukanKhataBackend.demo.modules.ingredient.mapper.IngredientPackageMapper;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;

import lombok.RequiredArgsConstructor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class IngredientPackageCacheService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    IngredientPackageCacheService.class
            );

    private final IngredientPackageRepository packageRepository;

    private final IngredientPackageMapper packageMapper;


    // =====================================================
    // 1. CACHE ALL PACKAGES OF AN INGREDIENT
    // =====================================================

    @Cacheable(
            cacheNames = CacheNames.INGREDIENT_PACKAGES,
            key = "'business:' + #p0 + ':ingredient:' + #p1"
    )
    public List<IngredientPackageResponse> getAllPackages(
            Long businessId,
            Long ingredientId
    ) {

        log.debug(
                "Package list cache miss. Business: {}, Ingredient: {}",
                businessId,
                ingredientId
        );

        List<IngredientPackage> packages =
                packageRepository
                        .findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
                                businessId,
                                ingredientId
                        );

        return packages.stream()
                .map(packageMapper::toResponse)
                .toList();
    }


    // =====================================================
    // 2. CACHE PACKAGE DETAILS
    // =====================================================

    @Cacheable(
            cacheNames = CacheNames.INGREDIENT_PACKAGE_DETAILS,
            key = "'business:' + #p0 + ':ingredient:' + #p1 + ':package:' + #p2"
    )
    public IngredientPackageResponse getPackageById(
            Long businessId,
            Long ingredientId,
            Long packageId
    ) {

        log.debug(
                "Package details cache miss. Business: {}, Ingredient: {}, Package: {}",
                businessId,
                ingredientId,
                packageId
        );

        IngredientPackage ingredientPackage =
                packageRepository
                        .findByIdAndBusinessIdAndIngredientId(
                                packageId,
                                businessId,
                                ingredientId
                        )
                        .orElseThrow(
                                () -> new ResourceNotFoundException(
                                        "Ingredient package not found"
                                )
                        );

        return packageMapper.toResponse(
                ingredientPackage
        );
    }


    // =====================================================
    // 3. EVICT PACKAGE LIST
    // =====================================================

    @CacheEvict(
            cacheNames = CacheNames.INGREDIENT_PACKAGES,
            key = "'business:' + #p0 + ':ingredient:' + #p1"
    )
    public void evictPackageList(
            Long businessId,
            Long ingredientId
    ) {

        log.debug(
                "Package list eviction requested. Business: {}, Ingredient: {}",
                businessId,
                ingredientId
        );
    }


    // =====================================================
    // 4. EVICT PACKAGE LIST AND DETAILS
    // =====================================================

    @Caching(evict = {

            @CacheEvict(
                    cacheNames = CacheNames.INGREDIENT_PACKAGES,
                    key = "'business:' + #p0 + ':ingredient:' + #p1"
            ),

            @CacheEvict(
                    cacheNames = CacheNames.INGREDIENT_PACKAGE_DETAILS,
                    key = "'business:' + #p0 + ':ingredient:' + #p1 + ':package:' + #p2"
            )

    })
    public void evictPackageCaches(
            Long businessId,
            Long ingredientId,
            Long packageId
    ) {

        log.debug(
                "Package cache eviction requested. Business: {}, Ingredient: {}, Package: {}",
                businessId,
                ingredientId,
                packageId
        );
    }
}