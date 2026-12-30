package com.dukanKhataBackend.demo.modules.recipe.dto.request;

import com.dukanKhataBackend.demo.modules.recipe.enums.MeasurementUnit;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record RecipeIngredientRequest(

        @NotNull(message = "Ingredient ID is required")
        @Positive(message = "Invalid ingredient ID")
        Long ingredientId,

        @Positive(message = "Invalid package ID")
        Long packageId,

        @NotNull(message = "Ingredient quantity is required")
        @DecimalMin(
                value = "0.001",
                message = "Ingredient quantity must be greater than zero"
        )
        @Digits(
                integer = 11,
                fraction = 3,
                message = "Invalid ingredient quantity precision"
        )
        BigDecimal quantity,

        @NotNull(message = "Measurement unit is required")
        MeasurementUnit measurementUnit

) {

    @JsonIgnore
    @AssertTrue(
            message = "Package ID is required only for PACKAGE measurement"
    )
    public boolean isPackageSelectionValid() {

        if (measurementUnit == null) {
            return true;
        }

        if (measurementUnit == MeasurementUnit.PACKAGE) {
            return packageId != null;
        }

        return packageId == null;
    }

    @JsonIgnore
    @AssertTrue(
            message = "Piece quantity must be a whole number"
    )
    public boolean isPieceQuantityValid() {

        if (quantity == null || measurementUnit == null) {
            return true;
        }

        if (measurementUnit == MeasurementUnit.PIECE) {

            return quantity.stripTrailingZeros().scale() <= 0;
        }

        return true;
    }
}