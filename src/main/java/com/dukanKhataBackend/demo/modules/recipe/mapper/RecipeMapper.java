package com.dukanKhataBackend.demo.modules.recipe.mapper;

import com.dukanKhataBackend.demo.modules.product.entity.Product;

import com.dukanKhataBackend.demo.modules.recipe.dto.request.CreateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeIngredientResponse;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipePreviewResponse;

import com.dukanKhataBackend.demo.modules.recipe.entity.ProductRecipe;
import com.dukanKhataBackend.demo.modules.recipe.entity.RecipeIngredient;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
@RequiredArgsConstructor
public class RecipeMapper {

    private final RecipeIngredientMapper recipeIngredientMapper;

    // Convert validated recipe configuration into a new entity

    public ProductRecipe toEntity(
            Product product,
            CreateRecipeRequest request,
            Integer version,
            BigDecimal estimatedInputVolumeMl,
            BigDecimal usableOutputVolumeMl,
            Integer servingsPerBatch
    ) {

        return ProductRecipe.builder()
                .businessId(product.getBusinessId())
                .productId(product.getId())
                .version(version)

                .batchUnit(request.batchUnit().strip())
                .outputMode(request.outputMode())
                .lossMode(request.lossMode())

                .estimatedInputVolumeMl(
                        estimatedInputVolumeMl
                )

                .lossVolumeMl(request.lossVolumeMl())
                .lossPercentage(request.lossPercentage())

                .manualOutputVolumeMl(
                        request.manualOutputVolumeMl()
                )

                .usableOutputVolumeMl(
                        usableOutputVolumeMl
                )

                .servingSizeMl(request.servingSizeMl())
                .servingsPerBatch(servingsPerBatch)

                .batchCalculationMode(
                        request.batchCalculationMode()
                )

                .active(true)
                .build();
    }

    // Convert a saved recipe into a complete response DTO

    public RecipeResponse toResponse(
            ProductRecipe recipe,
            Product product,
            List<RecipeIngredient> recipeIngredients,
            BigDecimal remainingVolumeMl,
            BigDecimal estimatedRevenuePerBatch
    ) {

        return RecipeResponse.builder()
                .id(recipe.getId())
                .businessId(recipe.getBusinessId())
                .productId(recipe.getProductId())
                .productName(product.getName())
                .version(recipe.getVersion())

                .batchUnit(recipe.getBatchUnit())
                .outputMode(recipe.getOutputMode())
                .lossMode(recipe.getLossMode())

                .estimatedInputVolumeMl(
                        recipe.getEstimatedInputVolumeMl()
                )

                .lossVolumeMl(recipe.getLossVolumeMl())
                .lossPercentage(recipe.getLossPercentage())

                .manualOutputVolumeMl(
                        recipe.getManualOutputVolumeMl()
                )

                .usableOutputVolumeMl(
                        recipe.getUsableOutputVolumeMl()
                )

                .servingSizeMl(recipe.getServingSizeMl())
                .servingsPerBatch(recipe.getServingsPerBatch())
                .remainingVolumeMl(remainingVolumeMl)

                .batchCalculationMode(
                        recipe.getBatchCalculationMode()
                )

                .sellingUnit(product.getSellingUnit())
                .sellingPrice(product.getSellingPrice())

                .estimatedRevenuePerBatch(
                        estimatedRevenuePerBatch
                )

                .active(recipe.isActive())

                .ingredients(
                        recipeIngredientMapper.toResponseList(
                                recipeIngredients
                        )
                )

                .createdAt(recipe.getCreatedAt())
                .build();
    }

    // Map calculated recipe preview without saving any data

    public RecipePreviewResponse toPreviewResponse(
            Product product,
            CreateRecipeRequest request,
            Integer batchCount,

            BigDecimal estimatedInputVolumePerBatchMl,
            BigDecimal productionLossPerBatchMl,
            BigDecimal usableOutputPerBatchMl,

            Integer servingsPerBatch,
            BigDecimal remainingVolumePerBatchMl,

            BigDecimal totalInputVolumeMl,
            BigDecimal totalProductionLossMl,
            BigDecimal totalUsableOutputMl,

            Long totalServings,
            BigDecimal totalRemainingVolumeMl,

            BigDecimal estimatedRevenuePerBatch,
            BigDecimal totalEstimatedRevenue,

            List<RecipeIngredientResponse> ingredientsPerBatch,
            List<RecipeIngredientResponse> totalIngredientRequirements
    ) {

        return RecipePreviewResponse.builder()
                .productId(product.getId())
                .productName(product.getName())

                .batchUnit(request.batchUnit().strip())
                .outputMode(request.outputMode())

                .batchCalculationMode(
                        request.batchCalculationMode()
                )

                .batchCount(batchCount)

                .estimatedInputVolumePerBatchMl(
                        estimatedInputVolumePerBatchMl
                )

                .productionLossPerBatchMl(
                        productionLossPerBatchMl
                )

                .usableOutputPerBatchMl(
                        usableOutputPerBatchMl
                )

                .servingSizeMl(request.servingSizeMl())
                .servingsPerBatch(servingsPerBatch)

                .remainingVolumePerBatchMl(
                        remainingVolumePerBatchMl
                )

                .totalInputVolumeMl(totalInputVolumeMl)
                .totalProductionLossMl(totalProductionLossMl)
                .totalUsableOutputMl(totalUsableOutputMl)

                .totalServings(totalServings)

                .totalRemainingVolumeMl(
                        totalRemainingVolumeMl
                )

                .sellingUnit(product.getSellingUnit())
                .sellingPrice(product.getSellingPrice())

                .estimatedRevenuePerBatch(
                        estimatedRevenuePerBatch
                )

                .totalEstimatedRevenue(
                        totalEstimatedRevenue
                )

                .ingredientsPerBatch(
                        List.copyOf(ingredientsPerBatch)
                )

                .totalIngredientRequirements(
                        List.copyOf(totalIngredientRequirements)
                )

                .build();
    }
}
