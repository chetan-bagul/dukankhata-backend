package com.dukanKhataBackend.demo.modules.inventory.calculation;

import static com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit.*;
import static java.math.BigDecimal.*;
import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import com.dukanKhataBackend.demo.modules.inventory.entity.StockMovement;
import com.dukanKhataBackend.demo.modules.inventory.mapper.StockMovementMapper;

class SplitStockTest {
    private final StockCalculationEngine engine =
            new StockCalculationEngine(new InventoryQuantityCalculator(), new InventoryCostCalculator());

    @Test void restockUsesLastClosingValueAndRejectsUnrepresentableReceipts() {
        var original = engine.calculateStockIn(ZERO, ZERO, valueOf(3), TEN, PIECE);
        var issue = engine.calculateStockOut(valueOf(3), original.averageUnitCostAfter(), ONE, PIECE);
        var receipt = engine.calculateStockIn(issue.quantityAfter(), issue.averageUnitCostAfter(), ONE, ONE, PIECE);
        assertEquals(new BigDecimal("7.67"),receipt.inventoryValueAfter());
        assertEquals(new BigDecimal("1.00"),receipt.movementValue());
        assertEquals(new BigDecimal("2.55666667"),receipt.averageUnitCostAfter());
        assertThrows(com.dukanKhataBackend.demo.common.exception.BusinessException.class,
                () -> engine.calculateStockIn(ZERO,ZERO,valueOf(3000000),new BigDecimal("0.01"),GRAM));
    }

    @Test void previewTracksSharedIngredientsInPostingOrder() {
        var issues = new StockIssuePreview(engine);
        var qty = new BigDecimal("0.375");
        var portion = new BigDecimal("0.125");
        var avg = engine.calculateStockIn(ZERO, ZERO, qty, TEN, GRAM).averageUnitCostAfter();
        assertEquals(new BigDecimal("3.33"), issues.issue(1, qty, avg, portion, GRAM));
        assertEquals(new BigDecimal("3.33"), issues.issue(2, qty, avg, portion, GRAM));
        assertEquals(new BigDecimal("3.34"), issues.issue(1, qty, avg, portion, GRAM));
        assertEquals(new BigDecimal("3.33"), issues.issue(1, qty, avg, portion, GRAM));
    }

    @Test void zeroPaiseIsAStoredValueAndNullMeansLegacy() {
        var mapper = new StockMovementMapper();
        var builder = StockMovement.builder().quantity(ONE.negate()).unitCost(new BigDecimal("3.33333333"));
        assertEquals(new BigDecimal("3.33"), mapper.calculateMovementValue(builder.build()));
        assertEquals(new BigDecimal("3.34"), mapper.calculateMovementValue(
                builder.movementAmount(new BigDecimal("3.34")).build()));
        assertEquals(ZERO, mapper.calculateMovementValue(builder.movementAmount(ZERO).build()));
    }
}
