
package com.dukanKhataBackend.demo.modules.inventory.dto.request;

import com.dukanKhataBackend.demo.modules.inventory.enums.InventoryItemType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

public record InventoryFilterRequest(

        InventoryItemType itemType,

        Boolean lowStockOnly,

        Boolean outOfStockOnly,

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
        Integer size,

        @Pattern(
                regexp = "id|createdAt|updatedAt|currentQuantity",
                message = "Invalid inventory sorting property"
        )
        String sortBy,

        @Pattern(
                regexp = "ASC|DESC",
                message = "Sort direction must be ASC or DESC"
        )
        String sortDirection

) {

    public InventoryFilterRequest {

        if (lowStockOnly == null) {
            lowStockOnly = false;
        }

        if (outOfStockOnly == null) {
            outOfStockOnly = false;
        }

        if (page == null) {
            page = 0;
        }

        if (size == null) {
            size = 10;
        }

        if (sortBy == null) {
            sortBy = "id";
        }

        if (sortDirection == null) {
            sortDirection = "ASC";
        }
    }
}
