package com.dukanKhataBackend.demo.modules.ingredient.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateIngredientPackageRequest(

        @NotBlank(message = "Package name is required")
        @Size(
                max = 100,
                message = "Package name cannot exceed 100 characters"
        )
        String packageName,

        @NotNull(message = "Quantity per package is required")
        @DecimalMin(
                value = "0.001",
                message = "Package quantity must be greater than zero"
        )
        @Digits(
                integer = 11,
                fraction = 3,
                message = "Invalid package quantity precision"
        )
        BigDecimal quantityPerPackage

) {
}