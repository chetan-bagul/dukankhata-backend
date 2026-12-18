package com.dukanKhataBackend.demo.modules.recipe.service.impl;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;
import com.dukanKhataBackend.demo.modules.product.repository.ProductRepository;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;

import com.dukanKhataBackend.demo.modules.recipe.dto.request.CreateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.UpdateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipePreviewRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipeIngredientRequest;

import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipePreviewResponse;

import com.dukanKhataBackend.demo.modules.recipe.cache.RecipeCacheService;
import com.dukanKhataBackend.demo.modules.recipe.entity.ProductRecipe;
import com.dukanKhataBackend.demo.modules.recipe.entity.RecipeIngredient;

import com.dukanKhataBackend.demo.modules.recipe.enums.MeasurementUnit;

import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeMapper;
import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeIngredientMapper;

import com.dukanKhataBackend.demo.modules.recipe.repository.ProductRecipeRepository;
import com.dukanKhataBackend.demo.modules.recipe.repository.RecipeIngredientRepository;

import com.dukanKhataBackend.demo.modules.recipe.security.RecipeBusinessAccess;

import com.dukanKhataBackend.demo.modules.recipe.service.RecipeService;
import com.dukanKhataBackend.demo.modules.recipe.calculation.RecipeCalculationService;
import com.dukanKhataBackend.demo.modules.recipe.calculation.model.RecipeCalculationResult;

import com.dukanKhataBackend.demo.common.exception.RecipeConflictException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;



@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecipeServiceImpl implements RecipeService {


    private final ProductRepository productRepository;

    private final IngredientRepository ingredientRepository;

    private final IngredientPackageRepository packageRepository;

    private final ProductRecipeRepository recipeRepository;

    private final RecipeIngredientRepository recipeIngredientRepository;

    private final RecipeMapper recipeMapper;

    private final RecipeIngredientMapper recipeIngredientMapper;

    private final RecipeCalculationService calculationService;

    private final RecipeBusinessAccess businessAccess;

    private final RecipeCacheService recipeCache;


    // ==================================================
    // PREVIEW RECIPE
    // ==================================================

    @Override
    public RecipePreviewResponse previewRecipe(
            Long businessId,
            Long productId,
            RecipePreviewRequest request
    ) {

        // Validate business ownership and active status

        businessAccess.requireActiveBusiness(businessId);


        // Validate product

        Product product = requireProduct(
                businessId,
                productId
        );

        requireConfigurableProduct(product);


        // Validate preview request

        if (request == null || request.recipe() == null) {

            throw new BusinessException(
                    "Recipe preview request is required"
            );
        }

        Integer batchCount = request.batchCount();

        if (batchCount == null
                || batchCount <= 0
                || batchCount > 10000) {

            throw new BusinessException(
                    "Batch count must be between 1 and 10000"
            );
        }


        // Calculate using current ingredient measurements

        RecipeCalculationResult result =
                calculateRecipe(
                        businessId,
                        product,
                        request.recipe(),
                        batchCount
                );


        // Return preview without saving anything

        return result.preview();
    }


    // ==================================================
    // CREATE RECIPE
    // ==================================================

    @Override
    @Transactional
    public RecipeResponse createRecipe(
            Long businessId,
            Long productId,
            CreateRecipeRequest request
    ) {

        // Acquire business lock first

        businessAccess.lockActiveBusiness(businessId);


        // Acquire product lock second

        Product product = lockProduct(
                businessId,
                productId
        );

        requireConfigurableProduct(product);


        // Only one active recipe per product

        boolean activeRecipeExists =
                recipeRepository
                        .existsByBusinessIdAndProductIdAndActiveTrue(
                                businessId,
                                productId
                        );

        if (activeRecipeExists) {

            throw new DuplicateResourceException(
                    "Product already has an active recipe. "
                            + "Update the existing recipe instead."
            );
        }


        // Calculate one batch before saving

        RecipeCalculationResult calculation =
                calculateRecipe(
                        businessId,
                        product,
                        request,
                        1
                );


        // Generate next recipe version

        Integer nextVersion =
                generateNextVersion(
                        businessId,
                        productId
                );


        // Save recipe and ingredient snapshots

        RecipeResponse response =
                saveRecipeVersion(
                        product,
                        request,
                        nextVersion,
                        calculation
                );


        recipeCache.evictProductRecipes(businessId, productId);

        log.debug(
                "Recipe created: businessId={}, productId={}, version={}",
                businessId,
                productId,
                nextVersion
        );

        return response;
    }


    // ==================================================
    // UPDATE RECIPE
    // ==================================================

    @Override
    @Transactional
    public RecipeResponse updateRecipe(
            Long businessId,
            Long productId,
            UpdateRecipeRequest request
    ) {

        businessAccess.lockActiveBusiness(businessId);


        Product product = lockProduct(
                businessId,
                productId
        );

        requireConfigurableProduct(product);


        if (request == null || request.recipe() == null) {

            throw new BusinessException(
                    "Recipe update request is required"
            );
        }


        // Retrieve currently active recipe

        ProductRecipe currentRecipe =
                requireActiveRecipe(
                        businessId,
                        productId
                );


        // Prevent outdated updates

        validateExpectedVersion(
                currentRecipe,
                request.expectedVersion()
        );


        // Validate and calculate new recipe first
        // Do not archive the old recipe before validation

        RecipeCalculationResult calculation =
                calculateRecipe(
                        businessId,
                        product,
                        request.recipe(),
                        1
                );


        Integer nextVersion =
                generateNextVersion(
                        businessId,
                        productId
                );


        // Archive previous recipe version

        currentRecipe.setActive(false);


        // Flush before inserting new active recipe
        // Required because only one active recipe is allowed

        recipeRepository.saveAndFlush(
                currentRecipe
        );


        // Create and save the new recipe version

        RecipeResponse response =
                saveRecipeVersion(
                        product,
                        request.recipe(),
                        nextVersion,
                        calculation
                );


        recipeCache.evictRecipeVersion(businessId, productId, currentRecipe.getId());

        log.debug(
                "Recipe updated: businessId={}, productId={}, oldVersion={}, newVersion={}",
                businessId,
                productId,
                currentRecipe.getVersion(),
                nextVersion
        );

        return response;
    }


    // ==================================================
    // GET ACTIVE RECIPE
    // ==================================================

    @Override
    public RecipeResponse getActiveRecipe(
            Long businessId,
            Long productId
    ) {

        businessAccess.requireOwnedBusiness(businessId);


        Product product = requireProduct(
                businessId,
                productId
        );


        return recipeCache.getActiveRecipe(businessId, productId, product);
    }

    @Override
    public RecipeResponse getRecipeById(Long businessId, Long productId, Long recipeId) {
        businessAccess.requireOwnedBusiness(businessId);
        Product product = requireProduct(businessId, productId);
        validateId(recipeId, "Recipe");
        return recipeCache.getRecipeById(businessId, productId, recipeId, product);
    }

    @Override
    public List<RecipeResponse> getRecipeHistory(Long businessId, Long productId) {
        businessAccess.requireOwnedBusiness(businessId);
        Product product = requireProduct(businessId, productId);
        return recipeCache.getRecipeHistory(businessId, productId, product);
    }

    // ==================================================
    // ARCHIVE RECIPE
    // ==================================================

    @Override
    @Transactional
    public RecipeResponse archiveRecipe(
            Long businessId,
            Long productId,
            Integer expectedVersion
    ) {

        businessAccess.lockActiveBusiness(businessId);


        Product product = lockProduct(
                businessId,
                productId
        );


        ProductRecipe recipe =
                requireActiveRecipe(
                        businessId,
                        productId
                );


        // Prevent an outdated archive request

        validateExpectedVersion(
                recipe,
                expectedVersion
        );


        // Archive recipe only
        // Preserve all recipe ingredient snapshots

        recipe.setActive(false);


        ProductRecipe archivedRecipe =
                recipeRepository.saveAndFlush(recipe);


        recipeCache.evictRecipeVersion(businessId, productId, archivedRecipe.getId());

        log.debug(
                "Recipe archived: businessId={}, productId={}, version={}",
                businessId,
                productId,
                recipe.getVersion()
        );


        return recipeCache.buildRecipeResponse(product, archivedRecipe);
    }


    // ==================================================
    // CALCULATE RECIPE
    // ==================================================

    private RecipeCalculationResult calculateRecipe(
            Long businessId,
            Product product,
            CreateRecipeRequest request,
            Integer batchCount
    ) {

        if (request == null) {

            throw new BusinessException(
                    "Recipe request is required"
            );
        }


        List<RecipeIngredientRequest> ingredientRequests =
                request.ingredients();


        if (ingredientRequests == null
                || ingredientRequests.isEmpty()) {

            throw new BusinessException(
                    "Recipe must contain at least one ingredient"
            );
        }

        if (ingredientRequests.size() > 100) {

            throw new BusinessException(
                    "Recipe cannot contain more than 100 ingredients"
            );
        }


        // Collect unique ingredient and package IDs

        Set<Long> ingredientIds = new HashSet<>();

        Set<Long> packageIds = new HashSet<>();


        for (RecipeIngredientRequest ingredientRequest
                : ingredientRequests) {

            if (ingredientRequest == null) {

                throw new BusinessException(
                        "Recipe ingredient is required"
                );
            }


            validateId(
                    ingredientRequest.ingredientId(),
                    "Ingredient"
            );


            // Each ingredient is allowed only once

            boolean added = ingredientIds.add(
                    ingredientRequest.ingredientId()
            );

            if (!added) {

                throw new BusinessException(
                        "Duplicate ingredient in recipe"
                );
            }


            // Validate package selection

            if (ingredientRequest.measurementUnit()
                    == MeasurementUnit.PACKAGE) {

                validateId(
                        ingredientRequest.packageId(),
                        "Package"
                );

                packageIds.add(
                        ingredientRequest.packageId()
                );

            } else if (ingredientRequest.packageId() != null) {

                throw new BusinessException(
                        "Package ID is allowed only for PACKAGE measurement"
                );
            }
        }


        // Fetch all ingredients using one database query

        List<Ingredient> ingredients =
                ingredientRepository
                        .findAllByBusinessIdAndIdIn(
                                businessId,
                                ingredientIds
                        );


        Map<Long, Ingredient> ingredientsById =
                new HashMap<>();


        for (Ingredient ingredient : ingredients) {

            ingredientsById.put(
                    ingredient.getId(),
                    ingredient
            );
        }


        // Ensure every requested ingredient exists

        for (Long ingredientId : ingredientIds) {

            Ingredient ingredient =
                    ingredientsById.get(ingredientId);

            if (ingredient == null) {

                throw new ResourceNotFoundException(
                        "Recipe ingredient not found"
                );
            }

            if (!ingredient.isActive()) {

                throw new BusinessException(
                        "Archived ingredients cannot be used in recipes"
                );
            }
        }


        // Fetch all selected packages using one query

        Map<Long, IngredientPackage> packagesById =
                new HashMap<>();


        if (!packageIds.isEmpty()) {

            List<IngredientPackage> packages =
                    packageRepository
                            .findAllByBusinessIdAndIdIn(
                                    businessId,
                                    packageIds
                            );


            for (IngredientPackage ingredientPackage
                    : packages) {

                packagesById.put(
                        ingredientPackage.getId(),
                        ingredientPackage
                );
            }
        }


        // Validate every selected package

        for (RecipeIngredientRequest ingredientRequest
                : ingredientRequests) {

            Long packageId = ingredientRequest.packageId();

            if (packageId == null) {

                continue;
            }


            IngredientPackage ingredientPackage =
                    packagesById.get(packageId);


            if (ingredientPackage == null) {

                throw new ResourceNotFoundException(
                        "Ingredient package not found"
                );
            }


            if (!ingredientPackage.getIngredientId()
                    .equals(ingredientRequest.ingredientId())) {

                throw new BusinessException(
                        "Selected package does not belong to the ingredient"
                );
            }


            if (!ingredientPackage.isActive()) {

                throw new BusinessException(
                        "Archived packages cannot be used in recipes"
                );
            }


            Ingredient ingredient =
                    ingredientsById.get(
                            ingredientRequest.ingredientId()
                    );


            if (ingredientPackage.getBaseUnit()
                    != ingredient.getBaseUnit()) {

                throw new BusinessException(
                        "Package base unit does not match ingredient base unit"
                );
            }
        }


        // Delegate mathematical calculation to Part 11.7

        return calculationService.calculate(
                product,
                request,
                batchCount,
                ingredientsById,
                packagesById
        );
    }


    // ==================================================
    // SAVE RECIPE VERSION
    // ==================================================

    private RecipeResponse saveRecipeVersion(
            Product product,
            CreateRecipeRequest request,
            Integer version,
            RecipeCalculationResult calculation
    ) {

        RecipePreviewResponse preview =
                calculation.preview();


        // Convert calculated result into recipe entity

        ProductRecipe recipe =
                recipeMapper.toEntity(
                        product,
                        request,
                        version,
                        preview.estimatedInputVolumePerBatchMl(),
                        preview.usableOutputPerBatchMl(),
                        preview.servingsPerBatch()
                );


        // Save recipe first to generate recipe ID

        ProductRecipe savedRecipe =
                recipeRepository.saveAndFlush(recipe);


        // Create ingredient snapshots

        List<RecipeIngredient> recipeIngredients =
                new ArrayList<>();


        for (var calculatedIngredient
                : calculation.calculatedIngredients()) {

            RecipeIngredient recipeIngredient =
                    recipeIngredientMapper.toEntity(
                            savedRecipe,
                            calculatedIngredient.request(),
                            calculatedIngredient.ingredient(),
                            calculatedIngredient.ingredientPackage(),
                            calculatedIngredient.conversion()
                                    .conversionFactor(),
                            calculatedIngredient.conversion()
                                    .normalizedQuantity()
                    );


            recipeIngredients.add(
                    recipeIngredient
            );
        }


        // Save all ingredient snapshots

        List<RecipeIngredient> savedIngredients =
                recipeIngredientRepository.saveAllAndFlush(
                        recipeIngredients
                );


        // Return complete recipe response

        return recipeMapper.toResponse(
                savedRecipe,
                product,
                savedIngredients,
                preview.remainingVolumePerBatchMl(),
                preview.estimatedRevenuePerBatch()
        );
    }


    // ==================================================
    // PRODUCT VALIDATION
    // ==================================================

    private Product requireProduct(
            Long businessId,
            Long productId
    ) {

        validateId(
                productId,
                "Product"
        );


        return productRepository
                .findByIdAndBusinessId(
                        productId,
                        businessId
                )
                .orElseThrow(
                        () -> new ResourceNotFoundException(
                                "Product not found"
                        )
                );
    }


    private Product lockProduct(
            Long businessId,
            Long productId
    ) {

        validateId(
                productId,
                "Product"
        );


        return productRepository
                .findByIdAndBusinessIdForUpdate(
                        productId,
                        businessId
                )
                .orElseThrow(
                        () -> new ResourceNotFoundException(
                                "Product not found"
                        )
                );
    }


    private void requireConfigurableProduct(
            Product product
    ) {

        if (!product.isActive()) {

            throw new BusinessException(
                    "Archived products cannot be configured"
            );
        }


        if (product.getTrackingType()
                != ProductTrackingType.BATCH_BASED) {

            throw new BusinessException(
                    "Only batch-based products support recipes"
            );
        }
    }


    // ==================================================
    // RECIPE VALIDATION
    // ==================================================

    private ProductRecipe requireActiveRecipe(
            Long businessId,
            Long productId
    ) {

        return recipeRepository
                .findByBusinessIdAndProductIdAndActiveTrue(
                        businessId,
                        productId
                )
                .orElseThrow(
                        () -> new ResourceNotFoundException(
                                "Active recipe not found"
                        )
                );
    }


    private Integer generateNextVersion(
            Long businessId,
            Long productId
    ) {

        Integer latestVersion =
                recipeRepository.findLatestVersion(
                        businessId,
                        productId
                );


        if (latestVersion == null) {

            latestVersion = 0;
        }


        if (latestVersion == Integer.MAX_VALUE) {

            throw new BusinessException(
                    "Maximum recipe version limit reached"
            );
        }


        return latestVersion + 1;
    }


    private void validateExpectedVersion(
            ProductRecipe currentRecipe,
            Integer expectedVersion
    ) {

        if (expectedVersion == null || expectedVersion <= 0) {

            throw new BusinessException(
                    "Expected recipe version is required"
            );
        }


        if (!expectedVersion.equals(
                currentRecipe.getVersion()
        )) {

            throw new RecipeConflictException(
                    "Recipe has been modified. "
                            + "Refresh the recipe and try again."
            );
        }
    }


    private void validateId(
            Long id,
            String resourceName
    ) {

        if (id == null || id <= 0) {

            throw new BusinessException(
                    "Invalid " + resourceName + " ID"
            );
        }
    }
}