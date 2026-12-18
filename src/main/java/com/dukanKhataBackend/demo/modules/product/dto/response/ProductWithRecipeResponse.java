package com.dukanKhataBackend.demo.modules.product.dto.response;

import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;

public record ProductWithRecipeResponse(ProductResponse product, RecipeResponse recipe) {}
