package com.dukanKhataBackend.demo.modules.recipe.dto.request;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientRequest;
import com.dukanKhataBackend.demo.modules.recipe.enums.MeasurementUnit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record RecipeIngredientConfigurationRequest(
    @Positive Long ingredientId,
    @Valid CreateIngredientRequest newIngredient,
    @NotNull @DecimalMin("0.001") @Digits(integer=11, fraction=3) BigDecimal quantity,
    @NotNull MeasurementUnit measurementUnit,
    @DecimalMin("0.001") @Digits(integer=11, fraction=3) BigDecimal quantityPerPackage
) {
    @AssertTrue(message="Select exactly one existing or new ingredient")
    public boolean isIngredientSelectionValid() {
        return (ingredientId != null) != (newIngredient != null);
    }
    @AssertTrue(message="Package size is required only for PACKAGE measurement")
    public boolean isPackageSelectionValid() {
        return (measurementUnit == MeasurementUnit.PACKAGE) == (quantityPerPackage != null);
    }
}
