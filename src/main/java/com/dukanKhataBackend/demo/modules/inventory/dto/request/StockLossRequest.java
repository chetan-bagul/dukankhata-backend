
package com.dukanKhataBackend.demo.modules.inventory.dto.request;

import com.dukanKhataBackend.demo.modules.inventory.enums.StockMovementType;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record StockLossRequest(

        @NotNull(message = "Stock loss type is required")
        StockMovementType movementType,

        @NotNull(message = "Stock loss quantity is required")
        @DecimalMin(
                value = "0.001",
                message = "Stock loss quantity must be positive"
        )
        @Digits(integer = 15, fraction = 3)
        BigDecimal quantity,

        @Positive(message = "Ingredient package ID must be positive")
        Long ingredientPackageId,

        @NotBlank(message = "Stock loss reason is required")
        @Size(
                max = 500,
                message = "Reason cannot exceed 500 characters"
        )
        String reason

) {

    @JsonIgnore
    @AssertTrue(
            message = "Only WASTAGE or DAMAGE is allowed"
    )
    public boolean isLossTypeValid() {

        if (movementType == null) {
            return true;
        }

        return movementType == StockMovementType.WASTAGE
                || movementType == StockMovementType.DAMAGE;
    }
}
