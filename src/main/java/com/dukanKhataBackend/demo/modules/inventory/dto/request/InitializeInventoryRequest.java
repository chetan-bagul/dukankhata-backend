
package com.dukanKhataBackend.demo.modules.inventory.dto.request;

import com.dukanKhataBackend.demo.modules.inventory.enums.InventoryItemType;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record InitializeInventoryRequest(

        @NotNull(message = "Inventory item type is required")
        InventoryItemType itemType,

        @Positive(message = "Ingredient ID must be positive")
        Long ingredientId,

        @Positive(message = "Product ID must be positive")
        Long productId,

        @NotNull(message = "Opening stock details are required")
        @Valid
        OpeningStockRequest openingStock,

        @NotNull(message = "Minimum stock level is required")
        @DecimalMin(
                value = "0.000",
                message = "Minimum stock cannot be negative"
        )
        @Digits(integer = 15, fraction = 3)
        BigDecimal minimumStockLevel

) {

    @JsonIgnore
    @AssertTrue(
            message = "Provide exactly one reference matching the inventory item type"
    )
    public boolean isItemReferenceValid() {

        if (itemType == null) {
            return true;
        }

        return switch (itemType) {

            case INGREDIENT ->
                    ingredientId != null
                            && productId == null;

            case PRODUCT ->
                    productId != null
                            && ingredientId == null;
        };
    }

    @JsonIgnore
    @AssertTrue(
            message = "Product opening stock cannot use an ingredient package"
    )
    public boolean isPackageReferenceValid() {

        if (itemType != InventoryItemType.PRODUCT
                || openingStock == null) {
            return true;
        }

        return openingStock.ingredientPackageId() == null;
    }
}
