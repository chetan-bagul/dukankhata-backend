package com.dukanKhataBackend.demo.modules.product.dto.request;

import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipeConfigurationRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record CreateProductWithRecipeRequest(
    @NotNull @Valid CreateProductRequest product,
    @NotNull @Valid RecipeConfigurationRequest recipe
) {}
