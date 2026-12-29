
package com.dukanKhataBackend.demo.modules.inventory.dto.request;

import com.dukanKhataBackend.demo.modules.inventory.enums.StockMovementType;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;

public record StockMovementFilterRequest(

        @Positive(message = "Inventory item ID must be positive")
        Long inventoryItemId,

        StockMovementType movementType,

        LocalDate startDate,

        LocalDate endDate,

        @Min(
                value = 0,
                message = "Page number cannot be negative"
        )
        Integer page,

        @Min(
                value = 1,
                message = "Page size must be at least 1"
        )
        @Max(
                value = 100,
                message = "Page size cannot exceed 100"
        )
        Integer size

) {

    public StockMovementFilterRequest {

        if (page == null) {
            page = 0;
        }

        if (size == null) {
            size = 10;
        }
    }

    @JsonIgnore
    @AssertTrue(
            message = "End date cannot be before start date"
    )
    public boolean isDateRangeValid() {

        if (startDate == null || endDate == null) {
            return true;
        }

        return !endDate.isBefore(startDate);
    }
}
