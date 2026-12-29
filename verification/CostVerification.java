import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.inventory.calculation.InventoryCostCalculator;
import com.dukanKhataBackend.demo.modules.inventory.calculation.InventoryQuantityCalculator;
import com.dukanKhataBackend.demo.modules.inventory.calculation.StockCalculationEngine;

import java.math.BigDecimal;

/** Checks the cost arithmetic for stock receipts, sales, and one production batch. */
public class CostVerification {
    public static void main(String[] args) {
        var stock = new StockCalculationEngine(new InventoryQuantityCalculator(), new InventoryCostCalculator());

        var firstReceipt = stock.calculateStockIn(
                amount("0"), amount("0"), amount("20"), amount("125"), BaseUnit.PIECE);
        assertAmount("20", firstReceipt.quantityAfter());
        assertAmount("6.25", firstReceipt.averageUnitCostAfter());

        var secondReceipt = stock.calculateStockIn(
                firstReceipt.quantityAfter(), firstReceipt.averageUnitCostAfter(),
                amount("30"), amount("210"), BaseUnit.PIECE);
        assertAmount("50", secondReceipt.quantityAfter());
        assertAmount("6.70", secondReceipt.averageUnitCostAfter());
        assertAmount("335", secondReceipt.inventoryValueAfter());

        var sale = stock.calculateStockOut(
                secondReceipt.quantityAfter(), secondReceipt.averageUnitCostAfter(),
                amount("10"), BaseUnit.PIECE);
        assertAmount("40", sale.quantityAfter());
        assertAmount("67", sale.movementValue());

        try {
            stock.calculateStockOut(amount("5"), amount("6.70"), amount("6"), BaseUnit.PIECE);
            throw new AssertionError("negative stock accepted");
        } catch (BusinessException expected) {
            // Removing six pieces from a balance of five must fail.
        }

        BigDecimal productionCost = amount("247");
        BigDecimal servings = amount("80");
        BigDecimal revenue = servings.multiply(amount("12"));
        assertAmount("3.0875", productionCost.divide(servings));
        assertAmount("960", revenue);
        assertAmount("713", revenue.subtract(productionCost));

        System.out.println("PASS: 11 cost and quantity assertions (including negative stock rejection)");
    }

    private static BigDecimal amount(String value) {
        return new BigDecimal(value);
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        if (amount(expected).compareTo(actual) != 0) {
            throw new AssertionError(expected + " != " + actual);
        }
    }
}
