package com.dukanKhataBackend.demo.modules.inventory.calculation;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/** One preview only. Consume shared ingredients in the same order as the save transaction. */
public final class StockIssuePreview {
    private final StockCalculationEngine engine;
    private final Map<Long, BigDecimal> remaining = new HashMap<>();

    public StockIssuePreview(StockCalculationEngine engine) {
        this.engine = engine;
    }

    public BigDecimal issue(long itemId, BigDecimal opening, BigDecimal average,
                            BigDecimal quantity, BaseUnit unit) {
        BigDecimal before = remaining.getOrDefault(itemId, opening);
        if (before.compareTo(quantity) < 0) {
            // Preserve shortage estimates. The ledger rejects the full save on insufficient stock.
            remaining.put(itemId, BigDecimal.ZERO);
            return quantity.multiply(average);
        }
        var result = engine.calculateStockOut(before, average, quantity, unit);
        remaining.put(itemId, result.quantityAfter());
        return result.movementValue();
    }
}
