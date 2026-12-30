package com.dukanKhataBackend.demo.modules.inventory.calculation;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

@Component
public class InventoryQuantityCalculator {

    public static final int QUANTITY_PRECISION = 18;

    public static final int QUANTITY_SCALE = 3;

    private static final BigDecimal THOUSAND =
            new BigDecimal("1000");

    // Validate and normalize a quantity already in its base unit

    public BigDecimal normalizeBaseQuantity(
            BigDecimal quantity,
            BaseUnit baseUnit
    ) {

        Objects.requireNonNull(
                baseUnit,
                "Base unit is required"
        );

        validateNonNegative(quantity);

        // Piece-based inventory must contain whole items

        if (baseUnit == BaseUnit.PIECE) {

            if (quantity.stripTrailingZeros().scale() > 0) {

                throw new IllegalArgumentException(
                        "Piece quantity must be a whole number"
                );
            }
        }

        return normalizeQuantity(quantity);
    }

    // Convert litres into millilitres

    public BigDecimal litresToMillilitres(
            BigDecimal litres
    ) {

        validateNonNegative(litres);

        BigDecimal millilitres =
                litres.multiply(THOUSAND);

        return normalizeBaseQuantity(
                millilitres,
                BaseUnit.ML
        );
    }

    // Convert kilograms into grams

    public BigDecimal kilogramsToGrams(
            BigDecimal kilograms
    ) {

        validateNonNegative(kilograms);

        BigDecimal grams =
                kilograms.multiply(THOUSAND);

        return normalizeBaseQuantity(
                grams,
                BaseUnit.GRAM
        );
    }

    // Convert an ingredient package quantity into base units

    public BigDecimal convertPackageQuantity(

            BigDecimal packageCount,

            BigDecimal quantityPerPackage,

            BaseUnit packageBaseUnit,

            BaseUnit inventoryBaseUnit

    ) {

        Objects.requireNonNull(
                packageBaseUnit,
                "Package base unit is required"
        );

        Objects.requireNonNull(
                inventoryBaseUnit,
                "Inventory base unit is required"
        );

        if (packageBaseUnit != inventoryBaseUnit) {

            throw new IllegalArgumentException(
                    "Package and inventory base units must match"
            );
        }

        validateNonNegative(packageCount);

        BigDecimal normalizedPackageSize =
                normalizeBaseQuantity(
                        quantityPerPackage,
                        packageBaseUnit
                );

        if (normalizedPackageSize.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Package size must be greater than zero"
            );
        }

        BigDecimal baseQuantity =
                packageCount.multiply(
                        normalizedPackageSize
                );

        return normalizeBaseQuantity(
                baseQuantity,
                inventoryBaseUnit
        );
    }

    // Require a strictly positive base quantity

    public BigDecimal requirePositiveQuantity(

            BigDecimal quantity,

            BaseUnit baseUnit

    ) {

        BigDecimal normalizedQuantity =
                normalizeBaseQuantity(
                        quantity,
                        baseUnit
                );

        if (normalizedQuantity.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Stock quantity must be greater than zero"
            );
        }

        return normalizedQuantity;
    }

    // Apply the inventory quantity precision

    private BigDecimal normalizeQuantity(
            BigDecimal quantity
    ) {

        BigDecimal normalizedQuantity;

        try {

            normalizedQuantity = quantity.setScale(
                    QUANTITY_SCALE,
                    RoundingMode.UNNECESSARY
            );

        } catch (ArithmeticException exception) {

            throw new IllegalArgumentException(
                    "Quantity exceeds supported decimal scale",
                    exception
            );
        }

        if (normalizedQuantity.precision()
                > QUANTITY_PRECISION) {

            throw new IllegalArgumentException(
                    "Quantity exceeds supported database precision"
            );
        }

        return normalizedQuantity;
    }

    // Reject missing and negative quantities

    private void validateNonNegative(
            BigDecimal quantity
    ) {

        Objects.requireNonNull(
                quantity,
                "Quantity is required"
        );

        if (quantity.signum() < 0) {

            throw new IllegalArgumentException(
                    "Quantity cannot be negative"
            );
        }
    }
}
