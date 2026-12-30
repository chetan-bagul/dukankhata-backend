package com.dukanKhataBackend.demo.modules.inventory.calculation;

import java.math.BigDecimal;

public record StockCalculationResult(

        BigDecimal quantityBefore,

        BigDecimal movementQuantity,

        BigDecimal quantityAfter,

        BigDecimal averageUnitCostBefore,

        BigDecimal averageUnitCostAfter,

        BigDecimal movementUnitCost,

        BigDecimal movementValue,

        BigDecimal inventoryValueAfter

) {

    // Check whether the calculation represents stock IN

    public boolean isStockIn() {

        return movementQuantity.signum() > 0;
    }

    // Check whether the calculation represents stock OUT

    public boolean isStockOut() {

        return movementQuantity.signum() < 0;
    }

    // Check whether a stock movement is required

    public boolean hasMovement() {

        return movementQuantity.signum() != 0;
    }
}
