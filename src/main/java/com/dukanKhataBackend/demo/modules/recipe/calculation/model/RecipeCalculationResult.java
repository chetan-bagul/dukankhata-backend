package com.dukanKhataBackend.demo.modules.recipe.calculation.model;

import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipePreviewResponse;

import java.util.List;

public record RecipeCalculationResult(

        RecipePreviewResponse preview,

        List<CalculatedIngredient> calculatedIngredients

) {

    public RecipeCalculationResult {

        calculatedIngredients =
                List.copyOf(calculatedIngredients);
    }
}