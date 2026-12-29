
package com.dukanKhataBackend.demo.modules.inventory.dto.response;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.inventory.enums.StockMovementType;

import java.math.BigDecimal;
import java.time.Instant;

public record StockMovementResponse(

        Long id,

        Long businessId,

        Long inventoryItemId,

        String itemName,

        StockMovementType movementType,

        BaseUnit baseUnit,

        BigDecimal quantity,

        BigDecimal quantityBefore,

        BigDecimal quantityAfter,

        BigDecimal unitCost,

        BigDecimal movementValue,

        boolean stockIn,

        String referenceType,

        Long referenceId,

        String reason,

        Instant createdAt

) {
}
