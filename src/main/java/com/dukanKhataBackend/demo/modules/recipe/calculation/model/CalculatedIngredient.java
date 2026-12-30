package com.dukanKhataBackend.demo.modules.recipe.calculation.model;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;

import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipeIngredientRequest;

public record CalculatedIngredient(

        RecipeIngredientRequest request,

        Ingredient ingredient,

        IngredientPackage ingredientPackage,

        MeasurementConversionResult conversion

) {
}