package com.dukanKhataBackend.demo.modules.recipe.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UpdateRecipeRequest(

        @NotNull(message = "Current recipe version is required")
        @Positive(message = "Invalid recipe version")
        Integer expectedVersion,

        @NotNull(message = "Recipe configuration is required")
        @Valid
        CreateRecipeRequest recipe

) {
}