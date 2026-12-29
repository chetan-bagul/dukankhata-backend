package com.dukanKhataBackend.demo.modules.ingredient.dto.response;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import lombok.Builder;

import java.math.BigDecimal;
import java.io.Serializable;
import java.time.Instant;

@Builder
public record IngredientPackageResponse(

        Long id,

        Long businessId,

        Long ingredientId,

        String packageName,

        BigDecimal quantityPerPackage,

        BaseUnit baseUnit,

        boolean active,

        Instant createdAt,

        Instant updatedAt

) implements Serializable {
    private static final long serialVersionUID = 1L;
}