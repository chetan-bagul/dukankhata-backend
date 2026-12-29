package com.dukanKhataBackend.demo.modules.recipe.dto.response;

import com.dukanKhataBackend.demo.modules.recipe.enums.BatchCalculationMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.RecipeOutputMode;

import lombok.Builder;

import java.math.BigDecimal;
import java.util.List;

@Builder
public record RecipePreviewResponse(

        Long productId,

        String productName,

        String batchUnit,

        RecipeOutputMode outputMode,

        BatchCalculationMode batchCalculationMode,

        Integer batchCount,

        BigDecimal estimatedInputVolumePerBatchMl,

        BigDecimal productionLossPerBatchMl,

        BigDecimal usableOutputPerBatchMl,

        BigDecimal servingSizeMl,

        Integer servingsPerBatch,

        BigDecimal remainingVolumePerBatchMl,

        BigDecimal totalInputVolumeMl,

        BigDecimal totalProductionLossMl,

        BigDecimal totalUsableOutputMl,

        Long totalServings,

        BigDecimal totalRemainingVolumeMl,

        String sellingUnit,

        BigDecimal sellingPrice,

        BigDecimal estimatedRevenuePerBatch,

        BigDecimal totalEstimatedRevenue,

        List<RecipeIngredientResponse> ingredientsPerBatch,

        List<RecipeIngredientResponse> totalIngredientRequirements

) {
}