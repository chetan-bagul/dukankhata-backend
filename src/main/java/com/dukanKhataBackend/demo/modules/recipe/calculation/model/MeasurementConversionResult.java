package com.dukanKhataBackend.demo.modules.recipe.calculation.model;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import java.math.BigDecimal;

public record MeasurementConversionResult(

        BaseUnit baseUnit,

        BigDecimal conversionFactor,

        BigDecimal normalizedQuantity

) {
}