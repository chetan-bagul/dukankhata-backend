
package com.dukanKhataBackend.demo.modules.inventory.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateIngredientTrackingRequest(

        @NotNull(message = "Inventory tracking selection is required")
        Boolean inventoryTrackingEnabled,

        @Valid
        OpeningStockRequest openingStock,

        @DecimalMin(
                value = "0.000",
                message = "Minimum stock cannot be negative"
        )
        @Digits(integer = 15, fraction = 3)
        BigDecimal minimumStockLevel,

        @Size(
                max = 500,
                message = "Reason cannot exceed 500 characters"
        )
        String reason

) {

    @JsonIgnore
    @AssertTrue(
            message = "Disabling inventory tracking cannot include opening stock or minimum stock"
    )
    public boolean isTrackingConfigurationValid() {

        if (inventoryTrackingEnabled == null) {
            return true;
        }

        if (!inventoryTrackingEnabled) {

            return openingStock == null
                    && minimumStockLevel == null;
        }

        return true;
    }
}
