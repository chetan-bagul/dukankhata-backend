package com.dukanKhataBackend.demo.modules.recipe.dto.request;

import com.dukanKhataBackend.demo.modules.recipe.enums.BatchCalculationMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.ProductionLossMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.RecipeOutputMode;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

public record CreateRecipeRequest(

        @NotBlank(message = "Batch unit is required")
        @Size(
                max = 50,
                message = "Batch unit cannot exceed 50 characters"
        )
        String batchUnit,

        @NotNull(message = "Output mode is required")
        RecipeOutputMode outputMode,

        @NotNull(message = "Production loss mode is required")
        ProductionLossMode lossMode,

        @DecimalMin("0.001")
        @Digits(integer = 11, fraction = 3)
        BigDecimal estimatedInputVolumeMl,

        @DecimalMin("0.000")
        @Digits(integer = 11, fraction = 3)
        BigDecimal lossVolumeMl,

        @DecimalMin("0.0000")
        @DecimalMax(value = "100", inclusive = false)
        @Digits(integer = 3, fraction = 4)
        BigDecimal lossPercentage,

        @DecimalMin("0.001")
        @Digits(integer = 11, fraction = 3)
        BigDecimal manualOutputVolumeMl,

        @DecimalMin("0.001")
        @Digits(integer = 11, fraction = 3)
        BigDecimal servingSizeMl,

        @Positive(message = "Fixed servings must be greater than zero")
        Integer servingsPerBatch,

        BatchCalculationMode batchCalculationMode,

        @NotEmpty(message = "At least one ingredient is required")
        @Size(
                max = 100,
                message = "A recipe cannot contain more than 100 ingredients"
        )
        List<@NotNull @Valid RecipeIngredientRequest> ingredients

) {

    @JsonIgnore
    @AssertTrue(message = "Invalid recipe output configuration")
    public boolean isOutputConfigurationValid() {

        if (outputMode == null) {
            return true;
        }

        if (outputMode == RecipeOutputMode.VOLUME_BASED) {

            return estimatedInputVolumeMl != null
                    && servingSizeMl != null
                    && batchCalculationMode != null
                    && servingsPerBatch == null;
        }

        return servingsPerBatch != null
                && estimatedInputVolumeMl == null
                && servingSizeMl == null
                && batchCalculationMode == null
                && lossMode == ProductionLossMode.NONE;
    }

    @JsonIgnore
    @AssertTrue(message = "Invalid production loss configuration")
    public boolean isLossConfigurationValid() {

        if (lossMode == null) {
            return true;
        }

        return switch (lossMode) {

            case NONE ->
                    lossVolumeMl == null
                            && lossPercentage == null
                            && manualOutputVolumeMl == null;

            case FIXED_VOLUME ->
                    lossVolumeMl != null
                            && estimatedInputVolumeMl != null
                            && lossVolumeMl.compareTo(
                            estimatedInputVolumeMl
                    ) < 0
                            && lossPercentage == null
                            && manualOutputVolumeMl == null;

            case PERCENTAGE ->
                    lossPercentage != null
                            && lossVolumeMl == null
                            && manualOutputVolumeMl == null;

            case MANUAL_OUTPUT ->
                    manualOutputVolumeMl != null
                            && lossVolumeMl == null
                            && lossPercentage == null;
        };
    }
}