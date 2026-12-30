
package com.dukanKhataBackend.demo.modules.inventory.dto.response;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.inventory.enums.InventoryItemType;

import java.math.BigDecimal;
import java.time.Instant;

public record InventoryItemResponse(

        Long id,

        Long businessId,

        InventoryItemType itemType,

        Long ingredientId,

        Long productId,

        String itemName,

        BaseUnit baseUnit,

        boolean inventoryTrackingEnabled,

        boolean active,

        BigDecimal currentQuantity,

        BigDecimal averageUnitCost,

        BigDecimal minimumStockLevel,

        BigDecimal inventoryValue,

        boolean lowStock,

        boolean outOfStock,

        Long version,

        Instant createdAt,

        Instant updatedAt

) {
}
