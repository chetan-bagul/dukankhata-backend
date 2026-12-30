package com.dukanKhataBackend.demo.modules.recipe.dto.response;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.recipe.enums.MeasurementUnit;

import lombok.Builder;

import java.math.BigDecimal;

@Builder
public record RecipeIngredientResponse(

        Long id,

        Long ingredientId,

        String ingredientName,

        Long packageId,

        String packageName,

        BigDecimal quantity,

        MeasurementUnit measurementUnit,

        BaseUnit baseUnit,

        BigDecimal conversionFactor,

        BigDecimal normalizedQuantity

) {
}