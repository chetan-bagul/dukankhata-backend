package com.dukanKhataBackend.demo.modules.ingredient.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateIngredientRequest(

        @NotBlank(message = "Ingredient name is required")
        @Size(
                max = 150,
                message = "Ingredient name cannot exceed 150 characters"
        )
        String name

) {
}