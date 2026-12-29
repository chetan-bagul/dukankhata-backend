
package com.dukanKhataBackend.demo.modules.inventory.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record OpeningStockRequest(

        @NotNull(message = "Opening stock quantity is required")
        @DecimalMin(
                value = "0.000",
                message = "Opening stock cannot be negative"
        )
        @Digits(integer = 15, fraction = 3)
        BigDecimal quantity,

        @NotNull(message = "Total opening stock cost is required")
        @DecimalMin(
                value = "0.00",
                message = "Opening stock cost cannot be negative"
        )
        @Digits(integer = 15, fraction = 2)
        BigDecimal totalCost,

        @Positive(message = "Ingredient package ID must be positive")
        Long ingredientPackageId

) {

    @JsonIgnore
    @AssertTrue(
            message = "Zero opening stock must have zero cost"
    )
    public boolean isOpeningStockCostValid() {

        if (quantity == null || totalCost == null) {
            return true;
        }

        if (quantity.signum() == 0) {
            return totalCost.signum() == 0;
        }

        return true;
    }
}
