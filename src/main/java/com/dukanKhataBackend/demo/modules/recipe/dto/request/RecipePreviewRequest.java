package com.dukanKhataBackend.demo.modules.recipe.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RecipePreviewRequest(

        @NotNull(message = "Recipe configuration is required")
        @Valid
        CreateRecipeRequest recipe,

        @NotNull(message = "Batch count is required")
        @Positive(message = "Batch count must be greater than zero")
        @Max(
                value = 10000,
                message = "Batch count cannot exceed 10000"
        )
        Integer batchCount

) {
}