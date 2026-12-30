
package com.dukanKhataBackend.demo.modules.inventory.dto.response;

import java.math.BigDecimal;

public record InventorySummaryResponse(

        Long businessId,

        long totalInventoryItems,

        long ingredientInventoryItems,

        long productInventoryItems,

        long lowStockItems,

        long outOfStockItems,

        BigDecimal totalInventoryValue

) {
}
