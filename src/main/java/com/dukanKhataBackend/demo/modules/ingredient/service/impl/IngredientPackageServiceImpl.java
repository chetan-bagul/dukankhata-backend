package com.dukanKhataBackend.demo.modules.ingredient.service.impl;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.ingredient.cache.IngredientPackageCacheService;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientPackageResponse;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;

import com.dukanKhataBackend.demo.modules.ingredient.mapper.IngredientPackageMapper;

import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;

import com.dukanKhataBackend.demo.modules.ingredient.service.IngredientPackageService;

import com.dukanKhataBackend.demo.modules.recipe.security.RecipeBusinessAccess;

import lombok.RequiredArgsConstructor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IngredientPackageServiceImpl
        implements IngredientPackageService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    IngredientPackageServiceImpl.class
            );

    private final IngredientRepository ingredientRepository;

    private final IngredientPackageRepository packageRepository;

    private final IngredientPackageMapper packageMapper;

    private final RecipeBusinessAccess businessAccess;

    private final IngredientPackageCacheService packageCacheService;


    // =====================================================
    // 1. CREATE INGREDIENT PACKAGE
    // =====================================================

    @Override
    @Transactional
    public IngredientPackageResponse createPackage(
            Long businessId,
            Long ingredientId,
            CreateIngredientPackageRequest request
    ) {

        // Validate ownership and lock active business.

        businessAccess.lockActiveBusiness(businessId);


        // Load ingredient directly from PostgreSQL.

        Ingredient ingredient =
                requireActiveIngredient(
                        businessId,
                        ingredientId
                );


        // Validate request.

        if (request == null) {
            throw new BusinessException(
                    "Ingredient package request is required"
            );
        }

        String packageName =
                validatePackageName(
                        request.packageName()
                );

        validateQuantity(
                request.quantityPerPackage()
        );


        // Check duplicate package name.

        boolean duplicate =
                packageRepository
                        .existsByBusinessIdAndIngredientIdAndNormalizedPackageName(
                                businessId,
                                ingredientId,
                                packageName
                        );

        if (duplicate) {
            throw new DuplicateResourceException(
                    "Ingredient package already exists"
            );
        }


        // Create package entity.

        IngredientPackage ingredientPackage =
                IngredientPackage.builder()
                        .businessId(businessId)
                        .ingredientId(ingredientId)
                        .packageName(packageName)
                        .quantityPerPackage(
                                request.quantityPerPackage()
                        )
                        .baseUnit(ingredient.getBaseUnit())
                        .active(true)
                        .build();


        // Save package in PostgreSQL.

        IngredientPackage savedPackage =
                packageRepository.saveAndFlush(
                        ingredientPackage
                );


        // Request list cache eviction.
        // Actual eviction occurs after transaction commit.

        packageCacheService.evictPackageList(
                businessId,
                ingredientId
        );

        log.debug(
                "Ingredient package created. Business: {}, Ingredient: {}, Package: {}",
                businessId,
                ingredientId,
                savedPackage.getId()
        );

        return packageMapper.toResponse(savedPackage);
    }


    // =====================================================
    // 2. GET ALL INGREDIENT PACKAGES
    // =====================================================

    @Override
    public List<IngredientPackageResponse> getAllPackages(
            Long businessId,
            Long ingredientId,
            Boolean active
    ) {

        // Validate ownership before accessing Redis.

        businessAccess.requireOwnedBusiness(
                businessId
        );


        // Verify ingredient belongs to this business.

        requireIngredient(
                businessId,
                ingredientId
        );


        // Retrieve complete package list from cache.

        List<IngredientPackageResponse> packages =
                packageCacheService.getAllPackages(
                        businessId,
                        ingredientId
                );


        // Return complete list when no filter is supplied.

        if (active == null) {
            return packages;
        }


        // Filter active or archived packages.

        return packages.stream()
                .filter(
                        ingredientPackage ->
                                ingredientPackage.active() == active
                )
                .toList();
    }


    // =====================================================
    // 3. GET INGREDIENT PACKAGE BY ID
    // =====================================================

    @Override
    public IngredientPackageResponse getPackageById(
            Long businessId,
            Long ingredientId,
            Long packageId
    ) {

        // Validate business ownership.

        businessAccess.requireOwnedBusiness(
                businessId
        );


        // Validate parent ingredient.

        requireIngredient(
                businessId,
                ingredientId
        );

        validatePackageId(packageId);


        // Retrieve package details from Redis or PostgreSQL.

        return packageCacheService.getPackageById(
                businessId,
                ingredientId,
                packageId
        );
    }


    // =====================================================
    // 4. UPDATE INGREDIENT PACKAGE
    // =====================================================

    @Override
    @Transactional
    public IngredientPackageResponse updatePackage(
            Long businessId,
            Long ingredientId,
            Long packageId,
            UpdateIngredientPackageRequest request
    ) {

        businessAccess.lockActiveBusiness(
                businessId
        );


        // Ingredient must be active.

        requireActiveIngredient(
                businessId,
                ingredientId
        );


        // Always load current package from PostgreSQL.

        IngredientPackage ingredientPackage =
                requirePackage(
                        businessId,
                        ingredientId,
                        packageId
                );


        // Archived packages cannot be updated.

        if (!ingredientPackage.isActive()) {
            throw new BusinessException(
                    "Archived ingredient package cannot be updated"
            );
        }


        // Validate request.

        if (request == null) {
            throw new BusinessException(
                    "Ingredient package request is required"
            );
        }

        String packageName =
                validatePackageName(
                        request.packageName()
                );

        validateQuantity(
                request.quantityPerPackage()
        );


        // Check duplicate name excluding current package.

        boolean duplicate =
                packageRepository
                        .existsByBusinessIdAndIngredientIdAndNormalizedPackageNameExcludingPackage(
                                businessId,
                                ingredientId,
                                packageName,
                                packageId
                        );

        if (duplicate) {
            throw new DuplicateResourceException(
                    "Ingredient package already exists"
            );
        }


        // Update allowed fields.
        // Base unit remains unchanged.

        ingredientPackage.setPackageName(
                packageName
        );

        ingredientPackage.setQuantityPerPackage(
                request.quantityPerPackage()
        );


        // Save updated package.

        IngredientPackage savedPackage =
                packageRepository.saveAndFlush(
                        ingredientPackage
                );


        // Invalidate list and details after successful commit.

        packageCacheService.evictPackageCaches(
                businessId,
                ingredientId,
                packageId
        );

        log.debug(
                "Ingredient package updated. Business: {}, Ingredient: {}, Package: {}",
                businessId,
                ingredientId,
                packageId
        );

        return packageMapper.toResponse(savedPackage);
    }


    // =====================================================
    // 5. ARCHIVE INGREDIENT PACKAGE
    // =====================================================

    @Override
    @Transactional
    public IngredientPackageResponse archivePackage(
            Long businessId,
            Long ingredientId,
            Long packageId
    ) {

        businessAccess.lockActiveBusiness(
                businessId
        );

        requireIngredient(
                businessId,
                ingredientId
        );


        // Retrieve package from PostgreSQL.

        IngredientPackage ingredientPackage =
                requirePackage(
                        businessId,
                        ingredientId,
                        packageId
                );


        // Return current state if already archived.

        if (!ingredientPackage.isActive()) {

            return packageMapper.toResponse(
                    ingredientPackage
            );
        }


        // Soft archive package.

        ingredientPackage.setActive(false);

        IngredientPackage savedPackage =
                packageRepository.saveAndFlush(
                        ingredientPackage
                );


        // Invalidate related cache entries.

        packageCacheService.evictPackageCaches(
                businessId,
                ingredientId,
                packageId
        );

        log.debug(
                "Ingredient package archived. Business: {}, Ingredient: {}, Package: {}",
                businessId,
                ingredientId,
                packageId
        );

        return packageMapper.toResponse(savedPackage);
    }


    // =====================================================
    // 6. RESTORE INGREDIENT PACKAGE
    // =====================================================

    @Override
    @Transactional
    public IngredientPackageResponse restorePackage(
            Long businessId,
            Long ingredientId,
            Long packageId
    ) {

        businessAccess.lockActiveBusiness(
                businessId
        );


        // Cannot restore package under archived ingredient.

        requireActiveIngredient(
                businessId,
                ingredientId
        );


        IngredientPackage ingredientPackage =
                requirePackage(
                        businessId,
                        ingredientId,
                        packageId
                );


        // Return current state if already active.

        if (ingredientPackage.isActive()) {

            return packageMapper.toResponse(
                    ingredientPackage
            );
        }


        // Restore package.

        ingredientPackage.setActive(true);

        IngredientPackage savedPackage =
                packageRepository.saveAndFlush(
                        ingredientPackage
                );


        // Invalidate package list and details.

        packageCacheService.evictPackageCaches(
                businessId,
                ingredientId,
                packageId
        );

        log.debug(
                "Ingredient package restored. Business: {}, Ingredient: {}, Package: {}",
                businessId,
                ingredientId,
                packageId
        );

        return packageMapper.toResponse(savedPackage);
    }


    // =====================================================
    // 7. REQUIRE INGREDIENT
    // =====================================================

    private Ingredient requireIngredient(
            Long businessId,
            Long ingredientId
    ) {

        validateIngredientId(ingredientId);

        return ingredientRepository
                .findByIdAndBusinessId(
                        ingredientId,
                        businessId
                )
                .orElseThrow(
                        () -> new ResourceNotFoundException(
                                "Ingredient not found"
                        )
                );
    }


    // =====================================================
    // 8. REQUIRE ACTIVE INGREDIENT
    // =====================================================

    private Ingredient requireActiveIngredient(
            Long businessId,
            Long ingredientId
    ) {

        Ingredient ingredient =
                requireIngredient(
                        businessId,
                        ingredientId
                );

        if (!ingredient.isActive()) {

            throw new BusinessException(
                    "Ingredient is archived"
            );
        }

        return ingredient;
    }


    // =====================================================
    // 9. REQUIRE INGREDIENT PACKAGE
    // =====================================================

    private IngredientPackage requirePackage(
            Long businessId,
            Long ingredientId,
            Long packageId
    ) {

        validatePackageId(packageId);

        return packageRepository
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
    }


    // =====================================================
    // 10. VALIDATE INGREDIENT ID
    // =====================================================

    private void validateIngredientId(
            Long ingredientId
    ) {

        if (ingredientId == null || ingredientId <= 0) {

            throw new BusinessException(
                    "Ingredient ID must be positive"
            );
        }
    }


    // =====================================================
    // 11. VALIDATE PACKAGE ID
    // =====================================================

    private void validatePackageId(
            Long packageId
    ) {

        if (packageId == null || packageId <= 0) {

            throw new BusinessException(
                    "Package ID must be positive"
            );
        }
    }


    // =====================================================
    // 12. VALIDATE PACKAGE NAME
    // =====================================================

    private String validatePackageName(
            String packageName
    ) {

        if (packageName == null || packageName.isBlank()) {

            throw new BusinessException(
                    "Package name is required"
            );
        }

        String normalizedName =
                packageName.strip();

        if (normalizedName.length() > 150) {

            throw new BusinessException(
                    "Package name cannot exceed 150 characters"
            );
        }

        return normalizedName;
    }


    // =====================================================
    // 13. VALIDATE PACKAGE QUANTITY
    // =====================================================

    private void validateQuantity(
            BigDecimal quantity
    ) {

        if (quantity == null) {

            throw new BusinessException(
                    "Quantity per package is required"
            );
        }

        if (quantity.compareTo(BigDecimal.ZERO) <= 0) {

            throw new BusinessException(
                    "Quantity per package must be positive"
            );
        }
    }
}