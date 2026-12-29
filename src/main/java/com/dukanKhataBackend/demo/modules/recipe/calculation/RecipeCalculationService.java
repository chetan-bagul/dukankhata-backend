package com.dukanKhataBackend.demo.modules.recipe.calculation;

import com.dukanKhataBackend.demo.common.exception.BusinessException;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;

import com.dukanKhataBackend.demo.modules.recipe.calculation.model.CalculatedIngredient;
import com.dukanKhataBackend.demo.modules.recipe.calculation.model.MeasurementConversionResult;
import com.dukanKhataBackend.demo.modules.recipe.calculation.model.RecipeCalculationResult;

import com.dukanKhataBackend.demo.modules.recipe.dto.request.CreateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipeIngredientRequest;

import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeIngredientResponse;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipePreviewResponse;

import com.dukanKhataBackend.demo.modules.recipe.enums.BatchCalculationMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.ProductionLossMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.RecipeOutputMode;

import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeIngredientMapper;
import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RecipeCalculationService {

    private static final BigDecimal HUNDRED =
            new BigDecimal("100");

    private final MeasurementConversionService
            measurementConversionService;

    private final RecipeIngredientMapper
            recipeIngredientMapper;

    private final RecipeMapper recipeMapper;

    // Main recipe calculation method

    public RecipeCalculationResult calculate(
            Product product,
            CreateRecipeRequest request,
            Integer batchCount,
            Map<Long, Ingredient> ingredientsById,
            Map<Long, IngredientPackage> packagesById
    ) {

        validateProduct(product);

        validateRecipeRequest(request);

        int batches =
                CalculationValidator.requireBatchCount(
                        batchCount
                );

        List<CalculatedIngredient> calculatedIngredients =
                calculateIngredients(
                        product,
                        request.ingredients(),
                        ingredientsById,
                        packagesById
                );

        List<RecipeIngredientResponse> ingredientsPerBatch =
                buildIngredientResponses(
                        calculatedIngredients
                );

        List<RecipeIngredientResponse> totalRequirements =
                calculateTotalRequirements(
                        ingredientsPerBatch,
                        batches
                );

        RecipePreviewResponse preview;

        if (request.outputMode()
                == RecipeOutputMode.VOLUME_BASED) {

            preview = calculateVolumeBasedRecipe(
                    product,
                    request,
                    batches,
                    calculatedIngredients,
                    ingredientsPerBatch,
                    totalRequirements
            );

        } else {

            preview = calculateFixedYieldRecipe(
                    product,
                    request,
                    batches,
                    ingredientsPerBatch,
                    totalRequirements
            );
        }

        return new RecipeCalculationResult(
                preview,
                calculatedIngredients
        );
    }

    // Validate product before recipe calculation

    private void validateProduct(
            Product product
    ) {

        if (product == null
                || product.getId() == null
                || product.getBusinessId() == null) {

            throw new BusinessException(
                    "Product not found"
            );
        }

        if (!product.isActive()) {

            throw new BusinessException(
                    "Archived products cannot be configured"
            );
        }

        if (product.getTrackingType()
                != ProductTrackingType.BATCH_BASED) {

            throw new BusinessException(
                    "Recipes are supported only for batch-based products"
            );
        }

        BigDecimal sellingPrice =
                product.getSellingPrice();

        if (sellingPrice == null
                || sellingPrice.signum() <= 0) {

            throw new BusinessException(
                    "Product selling price must be greater than zero"
            );
        }

        try {

            sellingPrice.setScale(
                    2,
                    RoundingMode.UNNECESSARY
            );

        } catch (ArithmeticException exception) {

            throw new BusinessException(
                    "Product selling price has invalid precision"
            );
        }
    }

    // Validate recipe configuration

    private void validateRecipeRequest(
            CreateRecipeRequest request
    ) {

        if (request == null) {

            throw new BusinessException(
                    "Recipe configuration is required"
            );
        }

        if (request.batchUnit() == null
                || request.batchUnit().isBlank()
                || request.batchUnit().length() > 50) {

            throw new BusinessException(
                    "Invalid batch unit"
            );
        }

        if (request.outputMode() == null
                || request.lossMode() == null) {

            throw new BusinessException(
                    "Output mode and loss mode are required"
            );
        }

        if (request.ingredients() == null
                || request.ingredients().isEmpty()) {

            throw new BusinessException(
                    "At least one ingredient is required"
            );
        }

        if (request.ingredients().size() > 100) {

            throw new BusinessException(
                    "Recipe cannot contain more than 100 ingredients"
            );
        }

        if (!request.isOutputConfigurationValid()) {

            throw new BusinessException(
                    "Invalid recipe output configuration"
            );
        }

        if (!request.isLossConfigurationValid()) {

            throw new BusinessException(
                    "Invalid production loss configuration"
            );
        }
    }

    // Calculate and validate all ingredient measurements

    private List<CalculatedIngredient> calculateIngredients(
            Product product,
            List<RecipeIngredientRequest> requests,
            Map<Long, Ingredient> ingredientsById,
            Map<Long, IngredientPackage> packagesById
    ) {

        if (ingredientsById == null
                || packagesById == null) {

            throw new BusinessException(
                    "Ingredient and package data are required"
            );
        }

        List<CalculatedIngredient> results =
                new ArrayList<>();

        Set<Long> selectedIngredientIds =
                new HashSet<>();

        for (RecipeIngredientRequest request : requests) {

            if (request == null
                    || request.ingredientId() == null
                    || request.ingredientId() <= 0) {

                throw new BusinessException(
                        "Invalid recipe ingredient"
                );
            }

            // Prevent duplicate ingredients

            if (!selectedIngredientIds.add(
                    request.ingredientId()
            )) {

                throw new BusinessException(
                        "An ingredient cannot appear more than once in a recipe"
                );
            }

            Ingredient ingredient =
                    ingredientsById.get(
                            request.ingredientId()
                    );

            if (ingredient == null) {

                throw new BusinessException(
                        "Selected ingredient not found"
                );
            }

            // Verify business consistency

            if (!Objects.equals(
                    ingredient.getBusinessId(),
                    product.getBusinessId()
            )) {

                throw new BusinessException(
                        "Ingredient does not belong to the product business"
                );
            }

            IngredientPackage ingredientPackage = null;

            if (request.packageId() != null) {

                ingredientPackage =
                        packagesById.get(
                                request.packageId()
                        );

                if (ingredientPackage == null) {

                    throw new BusinessException(
                            "Selected package not found"
                    );
                }
            }

            // Convert the ingredient measurement

            MeasurementConversionResult conversion =
                    measurementConversionService.convert(
                            request,
                            ingredient,
                            ingredientPackage
                    );

            results.add(
                    new CalculatedIngredient(
                            request,
                            ingredient,
                            ingredientPackage,
                            conversion
                    )
            );
        }

        return List.copyOf(results);
    }

    // Convert calculated ingredients into preview DTOs

    private List<RecipeIngredientResponse> buildIngredientResponses(
            List<CalculatedIngredient> calculatedIngredients
    ) {

        List<RecipeIngredientResponse> responses =
                new ArrayList<>();

        for (CalculatedIngredient calculated
                : calculatedIngredients) {

            RecipeIngredientResponse response =
                    recipeIngredientMapper.toPreviewResponse(
                            calculated.request(),
                            calculated.ingredient(),
                            calculated.ingredientPackage(),
                            calculated.conversion()
                                    .conversionFactor(),
                            calculated.conversion()
                                    .normalizedQuantity()
                    );

            responses.add(response);
        }

        return List.copyOf(responses);
    }

    // Calculate ingredient requirements for multiple batches

    private List<RecipeIngredientResponse> calculateTotalRequirements(
            List<RecipeIngredientResponse> ingredientsPerBatch,
            int batchCount
    ) {

        List<RecipeIngredientResponse> totalRequirements =
                new ArrayList<>();

        BigDecimal batches =
                BigDecimal.valueOf(batchCount);

        for (RecipeIngredientResponse ingredient
                : ingredientsPerBatch) {

            BigDecimal totalQuantity =
                    ingredient.quantity()
                            .multiply(batches);

            BigDecimal totalNormalizedQuantity =
                    ingredient.normalizedQuantity()
                            .multiply(batches);

            RecipeIngredientResponse response =
                    recipeIngredientMapper
                            .toTotalRequirementResponse(
                                    ingredient,
                                    totalQuantity,
                                    totalNormalizedQuantity
                            );

            totalRequirements.add(response);
        }

        return List.copyOf(totalRequirements);
    }

    // Calculate total liquid input per batch

    private BigDecimal calculateInputVolume(
            List<CalculatedIngredient> calculatedIngredients
    ) {

        BigDecimal inputVolume = BigDecimal.ZERO;

        for (CalculatedIngredient calculated
                : calculatedIngredients) {

            if (calculated.conversion().baseUnit()
                    == BaseUnit.ML) {

                inputVolume = inputVolume.add(
                        calculated.conversion()
                                .normalizedQuantity()
                );
            }
        }

        return CalculationValidator.requirePositiveQuantity(
                inputVolume,
                "Estimated liquid input volume"
        );
    }

    // Calculate usable output after production loss

    private BigDecimal calculateUsableOutput(
            CreateRecipeRequest request,
            BigDecimal inputVolume
    ) {

        BigDecimal usableOutput;

        switch (request.lossMode()) {

            case NONE -> {

                usableOutput = inputVolume;
            }

            case FIXED_VOLUME -> {

                BigDecimal lossVolume =
                        CalculationValidator
                                .requireNonNegativeQuantity(
                                        request.lossVolumeMl(),
                                        "Production loss volume"
                                );

                if (lossVolume.compareTo(inputVolume) >= 0) {

                    throw new BusinessException(
                            "Production loss must be less than input volume"
                    );
                }

                usableOutput =
                        inputVolume.subtract(lossVolume);
            }

            case PERCENTAGE -> {

                BigDecimal lossPercentage =
                        CalculationValidator.requirePercentage(
                                request.lossPercentage()
                        );

                BigDecimal remainingPercentage =
                        HUNDRED.subtract(lossPercentage);

                usableOutput =
                        inputVolume
                                .multiply(remainingPercentage)
                                .divide(
                                        HUNDRED,
                                        3,
                                        RoundingMode.HALF_UP
                                );
            }

            case MANUAL_OUTPUT -> {

                usableOutput =
                        CalculationValidator
                                .requirePositiveQuantity(
                                        request.manualOutputVolumeMl(),
                                        "Manual usable output"
                                );
            }

            default -> throw new BusinessException(
                    "Unsupported production loss mode"
            );
        }

        return CalculationValidator.requirePositiveQuantity(
                usableOutput,
                "Usable output volume"
        );
    }

    // Calculate complete servings per batch

    private int calculateServingsPerBatch(
            BigDecimal usableOutput,
            BigDecimal servingSize
    ) {

        BigDecimal servings =
                usableOutput.divideToIntegralValue(
                        servingSize
                );

        return CalculationValidator.requireServings(
                servings
        );
    }

    // Calculate estimated revenue

    private BigDecimal calculateRevenue(
            BigDecimal sellingPrice,
            long servings
    ) {

        return sellingPrice
                .multiply(BigDecimal.valueOf(servings))
                .setScale(
                        2,
                        RoundingMode.UNNECESSARY
                );
    }

    // Calculate volume-based recipes

    private RecipePreviewResponse calculateVolumeBasedRecipe(
            Product product,
            CreateRecipeRequest request,
            int batchCount,
            List<CalculatedIngredient> calculatedIngredients,
            List<RecipeIngredientResponse> ingredientsPerBatch,
            List<RecipeIngredientResponse> totalRequirements
    ) {

        BigDecimal inputVolume =
                calculateInputVolume(
                        calculatedIngredients
                );

        // Do not trust the frontend's calculated input volume

        BigDecimal requestedInputVolume =
                CalculationValidator.requirePositiveQuantity(
                        request.estimatedInputVolumeMl(),
                        "Requested input volume"
                );

        if (requestedInputVolume.compareTo(inputVolume) != 0) {

            throw new BusinessException(
                    "Estimated input volume does not match liquid ingredients. "
                            + "Expected: "
                            + inputVolume.toPlainString()
                            + " ml"
            );
        }

        BigDecimal servingSize =
                CalculationValidator.requirePositiveQuantity(
                        request.servingSizeMl(),
                        "Serving size"
                );

        BigDecimal usableOutput =
                calculateUsableOutput(
                        request,
                        inputVolume
                );

        BigDecimal productionLoss =
                inputVolume.subtract(usableOutput);

        int servingsPerBatch =
                calculateServingsPerBatch(
                        usableOutput,
                        servingSize
                );

        BigDecimal usedVolumePerBatch =
                servingSize.multiply(
                        BigDecimal.valueOf(servingsPerBatch)
                );

        BigDecimal remainingVolumePerBatch =
                usableOutput.subtract(usedVolumePerBatch);

        BigDecimal batches =
                BigDecimal.valueOf(batchCount);

        BigDecimal totalInputVolume =
                inputVolume.multiply(batches);

        BigDecimal totalProductionLoss =
                productionLoss.multiply(batches);

        BigDecimal totalUsableOutput =
                usableOutput.multiply(batches);

        long totalServings;

        BatchCalculationMode calculationMode =
                request.batchCalculationMode();

        // Calculate individual batch servings

        if (calculationMode
                == BatchCalculationMode.INDIVIDUAL_BATCH) {

            totalServings =
                    (long) servingsPerBatch * batchCount;

        } else if (calculationMode
                == BatchCalculationMode.COMBINED_VOLUME) {

            // Combine all usable production volume

            BigDecimal calculatedServings =
                    totalUsableOutput.divideToIntegralValue(
                            servingSize
                    );

            totalServings =
                    CalculationValidator.requireTotalServings(
                            calculatedServings
                    );

        } else {

            throw new BusinessException(
                    "Invalid batch calculation mode"
            );
        }

        BigDecimal totalUsedVolume =
                servingSize.multiply(
                        BigDecimal.valueOf(totalServings)
                );

        BigDecimal totalRemainingVolume =
                totalUsableOutput.subtract(
                        totalUsedVolume
                );

        BigDecimal estimatedRevenuePerBatch =
                calculateRevenue(
                        product.getSellingPrice(),
                        servingsPerBatch
                );

        BigDecimal totalEstimatedRevenue =
                calculateRevenue(
                        product.getSellingPrice(),
                        totalServings
                );

        // Map calculated information into response DTO

        return recipeMapper.toPreviewResponse(
                product,
                request,
                batchCount,

                inputVolume,
                productionLoss,
                usableOutput,

                servingsPerBatch,
                remainingVolumePerBatch,

                totalInputVolume,
                totalProductionLoss,
                totalUsableOutput,

                totalServings,
                totalRemainingVolume,

                estimatedRevenuePerBatch,
                totalEstimatedRevenue,

                ingredientsPerBatch,
                totalRequirements
        );
    }

    // Calculate fixed-yield recipes

    private RecipePreviewResponse calculateFixedYieldRecipe(
            Product product,
            CreateRecipeRequest request,
            int batchCount,
            List<RecipeIngredientResponse> ingredientsPerBatch,
            List<RecipeIngredientResponse> totalRequirements
    ) {

        if (request.lossMode()
                != ProductionLossMode.NONE) {

            throw new BusinessException(
                    "Fixed-yield recipes do not support volume loss"
            );
        }

        if (request.servingsPerBatch() == null
                || request.servingsPerBatch() <= 0) {

            throw new BusinessException(
                    "Fixed servings must be greater than zero"
            );
        }

        int servingsPerBatch =
                request.servingsPerBatch();

        long totalServings =
                (long) servingsPerBatch * batchCount;

        BigDecimal estimatedRevenuePerBatch =
                calculateRevenue(
                        product.getSellingPrice(),
                        servingsPerBatch
                );

        BigDecimal totalEstimatedRevenue =
                calculateRevenue(
                        product.getSellingPrice(),
                        totalServings
                );

        // Volume fields are not applicable for fixed yield

        return recipeMapper.toPreviewResponse(
                product,
                request,
                batchCount,

                null,
                null,
                null,

                servingsPerBatch,
                null,

                null,
                null,
                null,

                totalServings,
                null,

                estimatedRevenuePerBatch,
                totalEstimatedRevenue,

                ingredientsPerBatch,
                totalRequirements
        );
    }
}
