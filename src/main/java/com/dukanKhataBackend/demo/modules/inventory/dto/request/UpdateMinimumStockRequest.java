
package com.dukanKhataBackend.demo.modules.inventory.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record UpdateMinimumStockRequest(

        @NotNull(message = "Minimum stock level is required")
        @DecimalMin(
                value = "0.000",
                message = "Minimum stock cannot be negative"
        )
        @Digits(integer = 15, fraction = 3)
        BigDecimal minimumStockLevel

) {
}
