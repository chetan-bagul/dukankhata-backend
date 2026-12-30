package com.dukanKhataBackend.demo.modules.ingredient.dto.request;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateIngredientRequest(

        @NotBlank(message = "Ingredient name is required")
        @Size(
                max = 150,
                message = "Ingredient name cannot exceed 150 characters"
        )
        String name,

        @NotNull(message = "Base unit is required")
        BaseUnit baseUnit

) {
}