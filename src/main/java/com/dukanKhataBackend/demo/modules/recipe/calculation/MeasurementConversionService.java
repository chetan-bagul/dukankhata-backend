package com.dukanKhataBackend.demo.modules.recipe.calculation;

import com.dukanKhataBackend.demo.common.exception.BusinessException;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import com.dukanKhataBackend.demo.modules.recipe.enums.MeasurementUnit;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipeIngredientRequest;
import com.dukanKhataBackend.demo.modules.recipe.calculation.model.MeasurementConversionResult;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

@Service
public class MeasurementConversionService {

    private static final BigDecimal ONE =
            new BigDecimal("1.000");

    private static final BigDecimal THOUSAND =
            new BigDecimal("1000.000");

    // Main ingredient measurement conversion method

    public MeasurementConversionResult convert(
            RecipeIngredientRequest request,
            Ingredient ingredient,
            IngredientPackage ingredientPackage
    ) {

        validateIngredient(request, ingredient);

        BigDecimal quantity =
                CalculationValidator.requirePositiveQuantity(
                        request.quantity(),
                        "Ingredient quantity"
                );

        MeasurementUnit measurementUnit =
                request.measurementUnit();

        if (measurementUnit == null) {

            throw new BusinessException(
                    "Measurement unit is required"
            );
        }

        BaseUnit baseUnit = ingredient.getBaseUnit();

        BigDecimal conversionFactor;

        if (measurementUnit == MeasurementUnit.PACKAGE) {

            conversionFactor = getPackageConversionFactor(
                    request,
                    ingredient,
                    ingredientPackage
            );

        } else {

            if (request.packageId() != null
                    || ingredientPackage != null) {

                throw new BusinessException(
                        "Package is allowed only for PACKAGE measurement"
                );
            }

            conversionFactor = getDirectConversionFactor(
                    measurementUnit,
                    baseUnit
            );
        }

        BigDecimal exactQuantity =
                quantity.multiply(conversionFactor);

        // Piece-based ingredients cannot contain partial pieces

        if (baseUnit == BaseUnit.PIECE) {

            CalculationValidator.requireWholeNumber(
                    exactQuantity,
                    "Normalized piece quantity"
            );
        }

        // Match PostgreSQL numeric rounding

        BigDecimal normalizedQuantity =
                exactQuantity.setScale(
                        3,
                        RoundingMode.HALF_UP
                );

        normalizedQuantity =
                CalculationValidator.requirePositiveQuantity(
                        normalizedQuantity,
                        "Normalized ingredient quantity"
                );

        return new MeasurementConversionResult(
                baseUnit,
                conversionFactor,
                normalizedQuantity
        );
    }

    // Validate the selected ingredient

    private void validateIngredient(
            RecipeIngredientRequest request,
            Ingredient ingredient
    ) {

        if (request == null) {

            throw new BusinessException(
                    "Ingredient request is required"
            );
        }

        if (ingredient == null
                || ingredient.getId() == null) {

            throw new BusinessException(
                    "Ingredient not found"
            );
        }

        if (!Objects.equals(
                request.ingredientId(),
                ingredient.getId()
        )) {

            throw new BusinessException(
                    "Selected ingredient does not match the request"
            );
        }

        if (!ingredient.isActive()) {

            throw new BusinessException(
                    "Ingredient is archived: "
                            + ingredient.getName()
            );
        }

        if (ingredient.getBaseUnit() == null) {

            throw new BusinessException(
                    "Ingredient base unit is missing"
            );
        }
    }

    // Convert direct measurement units

    private BigDecimal getDirectConversionFactor(
            MeasurementUnit measurementUnit,
            BaseUnit baseUnit
    ) {

        return switch (measurementUnit) {

            case LITRE -> {

                validateBaseUnit(
                        baseUnit,
                        BaseUnit.ML
                );

                yield THOUSAND;
            }

            case ML -> {

                validateBaseUnit(
                        baseUnit,
                        BaseUnit.ML
                );

                yield ONE;
            }

            case KILOGRAM -> {

                validateBaseUnit(
                        baseUnit,
                        BaseUnit.GRAM
                );

                yield THOUSAND;
            }

            case GRAM -> {

                validateBaseUnit(
                        baseUnit,
                        BaseUnit.GRAM
                );

                yield ONE;
            }

            case PIECE -> {

                validateBaseUnit(
                        baseUnit,
                        BaseUnit.PIECE
                );

                yield ONE;
            }

            case PACKAGE -> throw new BusinessException(
                    "Package configuration is required"
            );
        };
    }

    // Validate measurement compatibility

    private void validateBaseUnit(
            BaseUnit actualBaseUnit,
            BaseUnit expectedBaseUnit
    ) {

        if (actualBaseUnit != expectedBaseUnit) {

            throw new BusinessException(
                    "Measurement is incompatible with ingredient base unit: "
                            + actualBaseUnit
            );
        }
    }

    // Calculate conversion factor from a selected package

    private BigDecimal getPackageConversionFactor(
            RecipeIngredientRequest request,
            Ingredient ingredient,
            IngredientPackage ingredientPackage
    ) {

        if (request.packageId() == null
                || ingredientPackage == null
                || ingredientPackage.getId() == null) {

            throw new BusinessException(
                    "Package selection is required"
            );
        }

        if (!Objects.equals(
                request.packageId(),
                ingredientPackage.getId()
        )) {

            throw new BusinessException(
                    "Selected package does not match the request"
            );
        }

        if (!ingredientPackage.isActive()) {

            throw new BusinessException(
                    "Selected package is archived"
            );
        }

        if (!Objects.equals(
                ingredientPackage.getIngredientId(),
                ingredient.getId()
        )) {

            throw new BusinessException(
                    "Package does not belong to the selected ingredient"
            );
        }

        if (!Objects.equals(
                ingredientPackage.getBusinessId(),
                ingredient.getBusinessId()
        )) {

            throw new BusinessException(
                    "Package does not belong to the ingredient business"
            );
        }

        validateBaseUnit(
                ingredientPackage.getBaseUnit(),
                ingredient.getBaseUnit()
        );

        BigDecimal conversionFactor =
                CalculationValidator.requirePositiveQuantity(
                        ingredientPackage.getQuantityPerPackage(),
                        "Package quantity"
                );

        if (ingredient.getBaseUnit() == BaseUnit.PIECE) {

            CalculationValidator.requireWholeNumber(
                    conversionFactor,
                    "Pieces per package"
            );
        }

        return conversionFactor;
    }
}
