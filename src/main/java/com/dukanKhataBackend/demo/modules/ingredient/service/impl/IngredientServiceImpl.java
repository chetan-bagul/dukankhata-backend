package com.dukanKhataBackend.demo.modules.ingredient.service.impl;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.ingredient.cache.IngredientCacheService;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientResponse;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;

import com.dukanKhataBackend.demo.modules.ingredient.mapper.IngredientMapper;

import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;

import com.dukanKhataBackend.demo.modules.ingredient.service.IngredientService;

import com.dukanKhataBackend.demo.modules.recipe.repository.RecipeIngredientRepository;
import com.dukanKhataBackend.demo.modules.recipe.security.RecipeBusinessAccess;
import com.dukanKhataBackend.demo.modules.inventory.cache.InventoryCacheService;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IngredientServiceImpl implements IngredientService {

    private final IngredientRepository ingredientRepository;

    private final IngredientPackageRepository packageRepository;

    private final RecipeIngredientRepository recipeIngredientRepository;

    private final IngredientMapper ingredientMapper;

    private final RecipeBusinessAccess businessAccess;

    private final IngredientCacheService ingredientCacheService;

    private final InventoryCacheService inventoryCacheService;


    // =====================================================
    // 1. CREATE INGREDIENT
    // =====================================================

    @Override
    @Transactional
    public IngredientResponse createIngredient(
            Long businessId,
            CreateIngredientRequest request
    ) {

        // Validate ownership and lock the business.

        businessAccess.lockActiveBusiness(businessId);


        // Validate incoming request.

        if (request == null) {
            throw new BusinessException(
                    "Ingredient request is required"
            );
        }

        String name = validateName(request.name());

        if (request.baseUnit() == null) {
            throw new BusinessException(
                    "Ingredient base unit is required"
            );
        }


        // Prevent duplicate ingredient names.

        boolean duplicate =
                ingredientRepository
                        .existsByBusinessIdAndNormalizedName(
                                businessId,
                                name
                        );

        if (duplicate) {
            throw new DuplicateResourceException(
                    "Ingredient already exists"
            );
        }


        // Convert request into entity.

        Ingredient ingredient =
                ingredientMapper.toEntity(
                        request,
                        businessId
                );

        ingredient.setName(name);


        // Save ingredient in PostgreSQL.

        Ingredient savedIngredient =
                ingredientRepository.saveAndFlush(
                        ingredient
                );


        // Invalidate ingredient list after successful commit.

        ingredientCacheService.evictIngredientList(
                businessId
        );

        log.debug(
                "Ingredient created. Business: {}, Ingredient: {}",
                businessId,
                savedIngredient.getId()
        );

        return ingredientMapper.toResponse(savedIngredient);
    }


    // =====================================================
    // 2. GET ALL INGREDIENTS
    // =====================================================

    @Override
    public List<IngredientResponse> getAllIngredients(
            Long businessId,
            Boolean active
    ) {

        // Ownership must be validated before cache access.

        businessAccess.requireOwnedBusiness(businessId);


        // Load complete list from Redis or PostgreSQL.

        List<IngredientResponse> ingredients =
                ingredientCacheService.getAllIngredients(
                        businessId
                );


        // Return all ingredients when no filter is supplied.

        if (active == null) {
            return ingredients;
        }


        // Apply active or archived filter.

        return ingredients.stream()
                .filter(
                        ingredient ->
                                ingredient.active() == active
                )
                .toList();
    }


    // =====================================================
    // 3. GET INGREDIENT BY ID
    // =====================================================

    @Override
    public IngredientResponse getIngredientById(
            Long businessId,
            Long ingredientId
    ) {

        businessAccess.requireOwnedBusiness(businessId);

        validateIngredientId(ingredientId);


        // Read ingredient details from cache.

        return ingredientCacheService.getIngredientById(
                businessId,
                ingredientId
        );
    }


    // =====================================================
    // 4. UPDATE INGREDIENT
    // =====================================================

    @Override
    @Transactional
    public IngredientResponse updateIngredient(
            Long businessId,
            Long ingredientId,
            UpdateIngredientRequest request
    ) {

        businessAccess.lockActiveBusiness(businessId);


        // Always load the current entity from PostgreSQL.
        // Do not use cached DTOs for write operations.

        Ingredient ingredient =
                requireIngredient(
                        businessId,
                        ingredientId
                );

        if (!ingredient.isActive()) {
            throw new BusinessException(
                    "Archived ingredient cannot be updated"
            );
        }

        if (request == null) {
            throw new BusinessException(
                    "Ingredient request is required"
            );
        }

        String name = validateName(request.name());


        // Check duplicate name excluding current ingredient.

        boolean duplicate =
                ingredientRepository
                        .existsByBusinessIdAndNormalizedNameExcludingIngredient(
                                businessId,
                                name,
                                ingredientId
                        );

        if (duplicate) {
            throw new DuplicateResourceException(
                    "Ingredient already exists"
            );
        }


        // Base unit remains unchanged.

        ingredient.setName(name);

        Ingredient savedIngredient =
                ingredientRepository.saveAndFlush(
                        ingredient
                );


        // Remove outdated list and detail caches.

        // Inventory details and filtered pages depend on this name and active flag.
        inventoryCacheService.evictInventoryCaches(businessId);
        ingredientCacheService.evictIngredientCaches(
                businessId,
                ingredientId
        );

        log.debug(
                "Ingredient updated. Business: {}, Ingredient: {}",
                businessId,
                ingredientId
        );

        return ingredientMapper.toResponse(savedIngredient);
    }


    // =====================================================
    // 5. ARCHIVE INGREDIENT
    // =====================================================

    @Override
    @Transactional
    public IngredientResponse archiveIngredient(
            Long businessId,
            Long ingredientId
    ) {

        businessAccess.lockActiveBusiness(businessId);

        Ingredient ingredient =
                requireIngredient(
                        businessId,
                        ingredientId
                );


        // Already archived: return current state.

        if (!ingredient.isActive()) {
            return ingredientMapper.toResponse(ingredient);
        }


        // Protect ingredients used by active recipes.

        boolean usedInActiveRecipe =
                recipeIngredientRepository
                        .isIngredientUsedInActiveRecipe(
                                businessId,
                                ingredientId
                        );

        if (usedInActiveRecipe) {
            throw new BusinessException(
                    "Ingredient is used in an active recipe"
            );
        }


        // Find all active packages belonging to ingredient.

        List<IngredientPackage> activePackages =
                packageRepository
                        .findAllByBusinessIdAndIngredientIdAndActiveOrderByPackageNameAsc(
                                businessId,
                                ingredientId,
                                true
                        );


        // Archive related packages.

        if (!activePackages.isEmpty()) {

            for (IngredientPackage ingredientPackage
                    : activePackages) {

                ingredientPackage.setActive(false);
            }

            packageRepository.saveAll(activePackages);
        }


        // Archive ingredient.

        ingredient.setActive(false);

        Ingredient savedIngredient =
                ingredientRepository.saveAndFlush(
                        ingredient
                );


        // Invalidate ingredient caches.

        // Inventory details and filtered pages depend on this name and active flag.
        inventoryCacheService.evictInventoryCaches(businessId);
        ingredientCacheService.evictIngredientCaches(
                businessId,
                ingredientId
        );


        // Invalidate affected package caches.

        for (IngredientPackage ingredientPackage
                : activePackages) {

            ingredientCacheService.evictArchivedPackageCaches(
                    businessId,
                    ingredientId,
                    ingredientPackage.getId()
            );
        }

        log.debug(
                "Ingredient archived. Business: {}, Ingredient: {}",
                businessId,
                ingredientId
        );

        return ingredientMapper.toResponse(savedIngredient);
    }


    // =====================================================
    // 6. RESTORE INGREDIENT
    // =====================================================

    @Override
    @Transactional
    public IngredientResponse restoreIngredient(
            Long businessId,
            Long ingredientId
    ) {

        businessAccess.lockActiveBusiness(businessId);

        Ingredient ingredient =
                requireIngredient(
                        businessId,
                        ingredientId
                );


        // Already active: return current state.

        if (ingredient.isActive()) {
            return ingredientMapper.toResponse(ingredient);
        }


        // Restore ingredient only.

        ingredient.setActive(true);

        Ingredient savedIngredient =
                ingredientRepository.saveAndFlush(
                        ingredient
                );


        // Remove outdated ingredient caches.

        // Inventory details and filtered pages depend on this name and active flag.
        inventoryCacheService.evictInventoryCaches(businessId);
        ingredientCacheService.evictIngredientCaches(
                businessId,
                ingredientId
        );

        log.debug(
                "Ingredient restored. Business: {}, Ingredient: {}",
                businessId,
                ingredientId
        );

        return ingredientMapper.toResponse(savedIngredient);
    }


    // =====================================================
    // 7. LOAD INGREDIENT FROM DATABASE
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
    // 8. VALIDATE INGREDIENT ID
    // =====================================================

    private void validateIngredientId(Long ingredientId) {

        if (ingredientId == null || ingredientId <= 0) {

            throw new BusinessException(
                    "Ingredient ID must be positive"
            );
        }
    }


    // =====================================================
    // 9. VALIDATE INGREDIENT NAME
    // =====================================================

    private String validateName(String name) {

        if (name == null || name.isBlank()) {

            throw new BusinessException(
                    "Ingredient name is required"
            );
        }

        String normalizedName = name.strip();

        if (normalizedName.length() > 150) {

            throw new BusinessException(
                    "Ingredient name cannot exceed 150 characters"
            );
        }

        return normalizedName;
    }
}