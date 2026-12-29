package com.dukanKhataBackend.demo.modules.inventory.calculation;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import com.dukanKhataBackend.demo.common.exception.BusinessException;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class StockCalculationEngine {

    private final InventoryQuantityCalculator
            quantityCalculator;

    private final InventoryCostCalculator
            costCalculator;

    // Calculate initial opening stock

    public StockCalculationResult calculateOpeningStock(

            BigDecimal openingQuantity,

            BigDecimal totalOpeningCost,

            BaseUnit baseUnit

    ) {

        BigDecimal normalizedQuantity =
                quantityCalculator.normalizeBaseQuantity(
                        openingQuantity,
                        baseUnit
                );

        BigDecimal zeroQuantity =
                quantityCalculator.normalizeBaseQuantity(
                        BigDecimal.ZERO,
                        baseUnit
                );

        BigDecimal openingUnitCost =
                costCalculator.calculateOpeningUnitCost(
                        normalizedQuantity,
                        totalOpeningCost
                );

        return receipt(totalOpeningCost, createResult(

                zeroQuantity,

                normalizedQuantity,

                normalizedQuantity,

                costCalculator.zeroUnitCost(),

                openingUnitCost,

                openingUnitCost
        ));
    }

    // Calculate stock addition with acquisition cost

    public StockCalculationResult calculateStockIn(

            BigDecimal currentQuantity,

            BigDecimal currentAverageUnitCost,

            BigDecimal incomingQuantity,

            BigDecimal incomingTotalCost,

            BaseUnit baseUnit

    ) {

        BigDecimal quantityBefore =
                quantityCalculator.normalizeBaseQuantity(
                        currentQuantity,
                        baseUnit
                );

        BigDecimal normalizedIncomingQuantity =
                quantityCalculator.requirePositiveQuantity(
                        incomingQuantity,
                        baseUnit
                );

        BigDecimal averageCostBefore =
                costCalculator.normalizeUnitCost(
                        currentAverageUnitCost
                );

        BigDecimal quantityAfter =
                quantityCalculator.normalizeBaseQuantity(

                        quantityBefore.add(
                                normalizedIncomingQuantity
                        ),

                        baseUnit
                );

        BigDecimal incomingUnitCost =
                costCalculator.calculateIncomingUnitCost(

                        normalizedIncomingQuantity,

                        incomingTotalCost
                );

        BigDecimal averageCostAfter =
                costCalculator.calculateWeightedAverageCost(

                        quantityBefore,

                        averageCostBefore,

                        normalizedIncomingQuantity,

                        incomingTotalCost
                );

        return receipt(incomingTotalCost, createResult(

                quantityBefore,

                normalizedIncomingQuantity,

                quantityAfter,

                averageCostBefore,

                averageCostAfter,

                incomingUnitCost
        ));
    }

    // Store the invoice amount, not the rounded unit price multiplied back by quantity.
    private StockCalculationResult receipt(BigDecimal invoice, StockCalculationResult result) {
        BigDecimal opening = costCalculator.calculateStockValue(
                result.quantityBefore(), result.averageUnitCostBefore());
        BigDecimal increase = result.inventoryValueAfter().subtract(opening);
        if (increase.compareTo(invoice) != 0) {
            throw new BusinessException("Stock cost cannot be represented exactly at this quantity. Check units and total.");
        }
        return result;
    }

    // Calculate stock deduction

    public StockCalculationResult calculateStockOut(

            BigDecimal currentQuantity,

            BigDecimal currentAverageUnitCost,

            BigDecimal outgoingQuantity,

            BaseUnit baseUnit

    ) {

        BigDecimal quantityBefore =
                quantityCalculator.normalizeBaseQuantity(
                        currentQuantity,
                        baseUnit
                );

        BigDecimal normalizedOutgoingQuantity =
                quantityCalculator.requirePositiveQuantity(
                        outgoingQuantity,
                        baseUnit
                );

        BigDecimal averageCostBefore =
                costCalculator.normalizeUnitCost(
                        currentAverageUnitCost
                );

        validateAvailableStock(

                quantityBefore,

                normalizedOutgoingQuantity
        );

        BigDecimal quantityAfter =
                quantityCalculator.normalizeBaseQuantity(

                        quantityBefore.subtract(
                                normalizedOutgoingQuantity
                        ),

                        baseUnit
                );

        // Stock OUT does not change weighted-average cost

        BigDecimal averageCostAfter =
                averageCostBefore;

        return createResult(

                quantityBefore,

                normalizedOutgoingQuantity.negate(),

                quantityAfter,

                averageCostBefore,

                averageCostAfter,

                averageCostBefore
        );
    }

    // Calculate manual stock increase at existing average cost

    public StockCalculationResult calculateAdjustmentIn(

            BigDecimal currentQuantity,

            BigDecimal currentAverageUnitCost,

            BigDecimal adjustmentQuantity,

            BaseUnit baseUnit

    ) {

        BigDecimal quantityBefore =
                quantityCalculator.normalizeBaseQuantity(
                        currentQuantity,
                        baseUnit
                );

        BigDecimal normalizedAdjustment =
                quantityCalculator.requirePositiveQuantity(
                        adjustmentQuantity,
                        baseUnit
                );

        BigDecimal averageUnitCost =
                costCalculator.normalizeUnitCost(
                        currentAverageUnitCost
                );

        BigDecimal quantityAfter =
                quantityCalculator.normalizeBaseQuantity(

                        quantityBefore.add(
                                normalizedAdjustment
                        ),

                        baseUnit
                );

        return createResult(

                quantityBefore,

                normalizedAdjustment,

                quantityAfter,

                averageUnitCost,

                averageUnitCost,

                averageUnitCost
        );
    }

    // Calculate manual stock decrease

    public StockCalculationResult calculateAdjustmentOut(

            BigDecimal currentQuantity,

            BigDecimal currentAverageUnitCost,

            BigDecimal adjustmentQuantity,

            BaseUnit baseUnit

    ) {

        return calculateStockOut(

                currentQuantity,

                currentAverageUnitCost,

                adjustmentQuantity,

                baseUnit
        );
    }

    // Prevent stock from becoming negative

    public void validateAvailableStock(

            BigDecimal availableQuantity,

            BigDecimal requiredQuantity

    ) {

        if (availableQuantity == null
                || requiredQuantity == null) {

            throw new IllegalArgumentException(
                    "Available and required quantities are mandatory"
            );
        }

        if (availableQuantity.signum() < 0
                || requiredQuantity.signum() < 0) {

            throw new IllegalArgumentException(
                    "Stock quantities cannot be negative"
            );
        }

        if (requiredQuantity.compareTo(
                availableQuantity
        ) > 0) {

            throw new BusinessException(

                    "Insufficient stock. Available: "

                            + availableQuantity.toPlainString()

                            + ", required: "

                            + requiredQuantity.toPlainString()
            );
        }
    }

    // Build a consistent calculation result

    private StockCalculationResult createResult(

            BigDecimal quantityBefore,

            BigDecimal movementQuantity,

            BigDecimal quantityAfter,

            BigDecimal averageCostBefore,

            BigDecimal averageCostAfter,

            BigDecimal movementUnitCost

    ) {

        BigDecimal inventoryValueAfter =
                costCalculator.calculateStockValue(

                        quantityAfter,

                        averageCostAfter
                );

        // The rounded closing value becomes the next opening value. Split issues
        // therefore conserve the carrying value, even for repeating unit costs.
        BigDecimal movementValue = inventoryValueAfter.subtract(
                costCalculator.calculateStockValue(quantityBefore, averageCostBefore)).abs();

        return new StockCalculationResult(

                quantityBefore,

                movementQuantity,

                quantityAfter,

                averageCostBefore,

                averageCostAfter,

                movementUnitCost,

                movementValue,

                inventoryValueAfter
        );
    }
}
