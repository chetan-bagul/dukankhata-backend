package com.dukanKhataBackend.demo.modules.inventory.calculation;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class ProductionConsumptionCalculator {

    private final InventoryQuantityCalculator
            quantityCalculator;

    private final StockCalculationEngine
            stockCalculationEngine;

    // Normalized ingredient requirement for one batch

    public record IngredientRequirement(

            Long ingredientId,

            String ingredientName,

            BaseUnit baseUnit,

            BigDecimal quantityPerBatch,

            boolean inventoryTrackingEnabled

    ) {
    }

    // Calculated ingredient consumption for production

    public record IngredientConsumption(

            Long ingredientId,

            String ingredientName,

            BaseUnit baseUnit,

            BigDecimal requiredQuantity,

            boolean inventoryTrackingEnabled

    ) {
    }

    // Calculate ingredient consumption for actual batches

    public List<IngredientConsumption>
    calculateConsumption(

            BigDecimal batchCount,

            List<IngredientRequirement> ingredients

    ) {

        validateBatchCount(batchCount);

        Objects.requireNonNull(
                ingredients,
                "Recipe ingredients are required"
        );

        if (ingredients.isEmpty()) {

            throw new IllegalArgumentException(
                    "Recipe must contain at least one ingredient"
            );
        }

        Map<Long, IngredientConsumption> consumptionMap =
                new LinkedHashMap<>();

        for (IngredientRequirement ingredient : ingredients) {

            validateIngredient(ingredient);

            BigDecimal requiredQuantity =
                    calculateRequiredQuantity(

                            ingredient.quantityPerBatch(),

                            batchCount,

                            ingredient.baseUnit()
                    );

            IngredientConsumption consumption =
                    new IngredientConsumption(

                            ingredient.ingredientId(),

                            ingredient.ingredientName(),

                            ingredient.baseUnit(),

                            requiredQuantity,

                            ingredient.inventoryTrackingEnabled()
                    );

            mergeConsumption(
                    consumptionMap,
                    consumption
            );
        }

        return List.copyOf(
                consumptionMap.values()
        );
    }

    // Calculate one ingredient's required base quantity

    public BigDecimal calculateRequiredQuantity(

            BigDecimal quantityPerBatch,

            BigDecimal batchCount,

            BaseUnit baseUnit

    ) {

        validateBatchCount(batchCount);

        BigDecimal normalizedQuantity =
                quantityCalculator.requirePositiveQuantity(

                        quantityPerBatch,

                        baseUnit
                );

        BigDecimal requiredQuantity =
                normalizedQuantity.multiply(
                        batchCount
                );

        return quantityCalculator.requirePositiveQuantity(

                requiredQuantity,

                baseUnit
        );
    }

    // Return only ingredients that require inventory deductions

    public List<IngredientConsumption>
    getTrackedConsumption(

            List<IngredientConsumption> consumption

    ) {

        Objects.requireNonNull(
                consumption,
                "Ingredient consumption is required"
        );

        List<IngredientConsumption> trackedIngredients =
                new ArrayList<>();

        for (IngredientConsumption ingredient : consumption) {

            if (ingredient.inventoryTrackingEnabled()) {

                trackedIngredients.add(ingredient);
            }
        }

        return List.copyOf(trackedIngredients);
    }

    // Calculate stock deduction for a tracked ingredient

    public StockCalculationResult
    calculateTrackedStockDeduction(

            IngredientConsumption consumption,

            BigDecimal currentQuantity,

            BigDecimal currentAverageUnitCost

    ) {

        Objects.requireNonNull(
                consumption,
                "Ingredient consumption is required"
        );

        if (!consumption.inventoryTrackingEnabled()) {

            throw new IllegalArgumentException(
                    "Inventory deduction is not allowed "
                            + "for an untracked ingredient"
            );
        }

        return stockCalculationEngine.calculateStockOut(

                currentQuantity,

                currentAverageUnitCost,

                consumption.requiredQuantity(),

                consumption.baseUnit()
        );
    }

    // Combine repeated references to the same ingredient

    private void mergeConsumption(

            Map<Long, IngredientConsumption> consumptionMap,

            IngredientConsumption incoming

    ) {

        IngredientConsumption existing =
                consumptionMap.get(
                        incoming.ingredientId()
                );

        if (existing == null) {

            consumptionMap.put(
                    incoming.ingredientId(),
                    incoming
            );

            return;
        }

        if (existing.baseUnit() != incoming.baseUnit()) {

            throw new IllegalArgumentException(
                    "Conflicting ingredient base units"
            );
        }

        if (existing.inventoryTrackingEnabled()
                != incoming.inventoryTrackingEnabled()) {

            throw new IllegalArgumentException(
                    "Conflicting ingredient tracking settings"
            );
        }

        BigDecimal combinedQuantity =
                quantityCalculator.normalizeBaseQuantity(

                        existing.requiredQuantity().add(
                                incoming.requiredQuantity()
                        ),

                        existing.baseUnit()
                );

        IngredientConsumption combined =
                new IngredientConsumption(

                        existing.ingredientId(),

                        existing.ingredientName(),

                        existing.baseUnit(),

                        combinedQuantity,

                        existing.inventoryTrackingEnabled()
                );

        consumptionMap.put(
                combined.ingredientId(),
                combined
        );
    }

    // Validate actual production batch count

    private void validateBatchCount(
            BigDecimal batchCount
    ) {

        Objects.requireNonNull(
                batchCount,
                "Batch count is required"
        );

        if (batchCount.signum() <= 0) {

            throw new IllegalArgumentException(
                    "Batch count must be greater than zero"
            );
        }

        if (batchCount.stripTrailingZeros().scale() > 3) {

            throw new IllegalArgumentException(
                    "Batch count supports up to three decimal places"
            );
        }
    }

    // Validate normalized recipe ingredient information

    private void validateIngredient(
            IngredientRequirement ingredient
    ) {

        Objects.requireNonNull(
                ingredient,
                "Recipe ingredient is required"
        );

        if (ingredient.ingredientId() == null
                || ingredient.ingredientId() <= 0) {

            throw new IllegalArgumentException(
                    "Valid ingredient ID is required"
            );
        }

        if (ingredient.ingredientName() == null
                || ingredient.ingredientName().isBlank()) {

            throw new IllegalArgumentException(
                    "Ingredient name is required"
            );
        }

        Objects.requireNonNull(
                ingredient.baseUnit(),
                "Ingredient base unit is required"
        );

        quantityCalculator.requirePositiveQuantity(

                ingredient.quantityPerBatch(),

                ingredient.baseUnit()
        );
    }
}
