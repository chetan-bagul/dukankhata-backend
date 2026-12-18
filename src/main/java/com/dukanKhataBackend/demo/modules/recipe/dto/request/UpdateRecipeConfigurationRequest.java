package com.dukanKhataBackend.demo.modules.recipe.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record UpdateRecipeConfigurationRequest(
    @NotNull @Positive Integer expectedVersion,
    @NotNull @Valid RecipeConfigurationRequest recipe
) {}
