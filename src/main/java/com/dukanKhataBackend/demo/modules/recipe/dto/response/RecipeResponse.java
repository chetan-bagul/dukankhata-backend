package com.dukanKhataBackend.demo.modules.recipe.dto.response;

import com.dukanKhataBackend.demo.modules.recipe.enums.BatchCalculationMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.ProductionLossMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.RecipeOutputMode;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Builder
public record RecipeResponse(

        Long id,

        Long businessId,

        Long productId,

        String productName,

        Integer version,

        String batchUnit,

        RecipeOutputMode outputMode,

        ProductionLossMode lossMode,

        BigDecimal estimatedInputVolumeMl,

        BigDecimal lossVolumeMl,

        BigDecimal lossPercentage,

        BigDecimal manualOutputVolumeMl,

        BigDecimal usableOutputVolumeMl,

        BigDecimal servingSizeMl,

        Integer servingsPerBatch,

        BigDecimal remainingVolumeMl,

        BatchCalculationMode batchCalculationMode,

        String sellingUnit,

        BigDecimal sellingPrice,

        BigDecimal estimatedRevenuePerBatch,

        boolean active,

        List<RecipeIngredientResponse> ingredients,

        Instant createdAt

) {
}