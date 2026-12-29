package com.dukanKhataBackend.demo.modules.product.dto.request;

import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateProductRequest(
        @NotBlank(message = "Product name is required")
                @Size(max = 150, message = "Product name must not exceed 150 characters")
                String name,
        @NotNull(message = "Product tracking type is required") ProductTrackingType trackingType,
        @NotBlank(message = "Selling unit is required")
                @Size(max = 50, message = "Selling unit must not exceed 50 characters")
                String sellingUnit,
        @NotNull(message = "Selling price is required")
                @DecimalMin(value = "0.01", message = "Selling price must be at least 0.01")
                @Digits(
                        integer = 10,
                        fraction = 2,
                        message =
                                "Selling price must have up to 10 integer digits and 2 decimal places")
                BigDecimal sellingPrice,
        String inventoryPolicy,
        @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal estimatedUnitCost,
        @Size(max = 50)
                java.util.Map<
                                @NotNull Long,
                                @NotNull @DecimalMin("0.001") @Digits(integer = 12, fraction = 3)
                                BigDecimal>
                        cupIngredients) {
    public CreateProductRequest(
            String name,
            ProductTrackingType trackingType,
            String sellingUnit,
            BigDecimal sellingPrice) {
        this(name, trackingType, sellingUnit, sellingPrice, null, null, null);
    }
}
