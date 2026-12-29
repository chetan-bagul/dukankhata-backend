package com.dukanKhataBackend.demo.modules.recipe.calculation;

import com.dukanKhataBackend.demo.common.exception.BusinessException;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class CalculationValidator {

    private static final BigDecimal MAX_QUANTITY =
            new BigDecimal("99999999999.999");

    private static final BigDecimal MIN_QUANTITY =
            new BigDecimal("0.001");

    private static final BigDecimal HUNDRED =
            new BigDecimal("100");

    private CalculationValidator() {
    }

    // Check positive quantity and database precision

    public static BigDecimal requirePositiveQuantity(
            BigDecimal value,
            String fieldName
    ) {

        BigDecimal quantity =
                requireNonNegativeQuantity(value, fieldName);

        if (quantity.compareTo(MIN_QUANTITY) < 0) {

            throw new BusinessException(
                    fieldName + " must be greater than zero"
            );
        }

        return quantity;
    }

    // Check non-negative quantity and database precision

    public static BigDecimal requireNonNegativeQuantity(
            BigDecimal value,
            String fieldName
    ) {

        if (value == null) {

            throw new BusinessException(
                    fieldName + " is required"
            );
        }

        if (value.signum() < 0) {

            throw new BusinessException(
                    fieldName + " cannot be negative"
            );
        }

        if (value.compareTo(MAX_QUANTITY) > 0) {

            throw new BusinessException(
                    fieldName + " exceeds the supported limit"
            );
        }

        try {

            return value.setScale(
                    3,
                    RoundingMode.UNNECESSARY
            );

        } catch (ArithmeticException exception) {

            throw new BusinessException(
                    fieldName
                            + " supports a maximum of 3 decimal places"
            );
        }
    }

    // Validate production loss percentage

    public static BigDecimal requirePercentage(
            BigDecimal value
    ) {

        if (value == null) {

            throw new BusinessException(
                    "Loss percentage is required"
            );
        }

        if (value.signum() < 0
                || value.compareTo(HUNDRED) >= 0) {

            throw new BusinessException(
                    "Loss percentage must be between 0 and less than 100"
            );
        }

        try {

            return value.setScale(
                    4,
                    RoundingMode.UNNECESSARY
            );

        } catch (ArithmeticException exception) {

            throw new BusinessException(
                    "Loss percentage supports a maximum of 4 decimal places"
            );
        }
    }

    // Validate whole-number quantities

    public static void requireWholeNumber(
            BigDecimal value,
            String fieldName
    ) {

        if (value == null
                || value.stripTrailingZeros().scale() > 0) {

            throw new BusinessException(
                    fieldName + " must be a whole number"
            );
        }
    }

    // Validate number of servings per batch

    public static int requireServings(
            BigDecimal servings
    ) {

        try {

            int result = servings.intValueExact();

            if (result <= 0) {

                throw new BusinessException(
                        "Recipe must produce at least one complete serving"
                );
            }

            return result;

        } catch (ArithmeticException exception) {

            throw new BusinessException(
                    "Servings per batch exceed the supported limit"
            );
        }
    }

    // Validate number of batches

    public static int requireBatchCount(
            Integer batchCount
    ) {

        if (batchCount == null
                || batchCount < 1
                || batchCount > 10000) {

            throw new BusinessException(
                    "Batch count must be between 1 and 10000"
            );
        }

        return batchCount;
    }

    // Validate total number of servings

    public static long requireTotalServings(
            BigDecimal servings
    ) {

        try {

            long result = servings.longValueExact();

            if (result <= 0) {

                throw new BusinessException(
                        "Total servings must be greater than zero"
                );
            }

            return result;

        } catch (ArithmeticException exception) {

            throw new BusinessException(
                    "Total servings exceed the supported limit"
            );
        }
    }
}
