package com.dukanKhataBackend.demo.modules.inventory.calculation;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

@Component
public class InventoryCostCalculator {

    public static final int UNIT_COST_PRECISION = 20;

    public static final int UNIT_COST_SCALE = 8;

    public static final int MONEY_SCALE = 2;

    private static final RoundingMode COST_ROUNDING =
            RoundingMode.HALF_UP;

    // Calculate average cost for opening stock

    public BigDecimal calculateOpeningUnitCost(

            BigDecimal openingQuantity,

            BigDecimal totalOpeningCost

    ) {

        validateNonNegative(
                openingQuantity,
                "Opening quantity"
        );

        validateNonNegative(
                totalOpeningCost,
                "Opening stock cost"
        );

        if (openingQuantity.signum() == 0) {

            if (totalOpeningCost.signum() != 0) {

                throw new IllegalArgumentException(
                        "Zero opening stock must have zero cost"
                );
            }

            return zeroUnitCost();
        }

        return divideCost(
                totalOpeningCost,
                openingQuantity
        );
    }

    // Calculate weighted-average cost after stock addition

    public BigDecimal calculateWeightedAverageCost(

            BigDecimal currentQuantity,

            BigDecimal currentAverageUnitCost,

            BigDecimal incomingQuantity,

            BigDecimal incomingTotalCost

    ) {

        validateNonNegative(
                currentQuantity,
                "Current quantity"
        );

        BigDecimal normalizedCurrentCost =
                normalizeUnitCost(
                        currentAverageUnitCost
                );

        validateNonNegative(
                incomingQuantity,
                "Incoming quantity"
        );

        validateNonNegative(
                incomingTotalCost,
                "Incoming total cost"
        );

        if (incomingQuantity.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Incoming quantity must be greater than zero"
            );
        }

        // Reuse the exact closing balance shown after the previous sale.
        BigDecimal currentStockValue = calculateStockValue(currentQuantity, normalizedCurrentCost);

        BigDecimal combinedStockValue =
                currentStockValue.add(
                        incomingTotalCost
                );

        BigDecimal combinedQuantity =
                currentQuantity.add(
                        incomingQuantity
                );

        return divideCost(
                combinedStockValue,
                combinedQuantity
        );
    }

    // Calculate the unit cost of an incoming movement

    public BigDecimal calculateIncomingUnitCost(

            BigDecimal incomingQuantity,

            BigDecimal incomingTotalCost

    ) {

        validateNonNegative(
                incomingQuantity,
                "Incoming quantity"
        );

        validateNonNegative(
                incomingTotalCost,
                "Incoming total cost"
        );

        if (incomingQuantity.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Incoming quantity must be greater than zero"
            );
        }

        return divideCost(
                incomingTotalCost,
                incomingQuantity
        );
    }

    // Calculate the displayed monetary value of stock

    public BigDecimal calculateStockValue(

            BigDecimal quantity,

            BigDecimal unitCost

    ) {

        validateNonNegative(
                quantity,
                "Stock quantity"
        );

        validateNonNegative(
                unitCost,
                "Unit cost"
        );

        return quantity.multiply(unitCost)

                .setScale(
                        MONEY_SCALE,
                        COST_ROUNDING
                );
    }

    // Normalize a unit cost before storing it

    public BigDecimal normalizeUnitCost(
            BigDecimal unitCost
    ) {

        validateNonNegative(
                unitCost,
                "Unit cost"
        );

        BigDecimal normalizedCost =
                unitCost.setScale(
                        UNIT_COST_SCALE,
                        COST_ROUNDING
                );

        if (normalizedCost.precision()
                > UNIT_COST_PRECISION) {

            throw new IllegalArgumentException(
                    "Unit cost exceeds database precision"
            );
        }

        return normalizedCost;
    }

    // Return a zero cost with the required decimal scale

    public BigDecimal zeroUnitCost() {

        return BigDecimal.ZERO.setScale(
                UNIT_COST_SCALE
        );
    }

    // Divide total cost by normalized quantity

    private BigDecimal divideCost(

            BigDecimal totalCost,

            BigDecimal quantity

    ) {

        BigDecimal unitCost = totalCost.divide(

                quantity,

                UNIT_COST_SCALE,

                COST_ROUNDING
        );

        return normalizeUnitCost(unitCost);
    }

    // Validate financial and quantity inputs

    private void validateNonNegative(

            BigDecimal value,

            String fieldName

    ) {

        Objects.requireNonNull(
                value,
                fieldName + " is required"
        );

        if (value.signum() < 0) {

            throw new IllegalArgumentException(
                    fieldName + " cannot be negative"
            );
        }
    }
}
