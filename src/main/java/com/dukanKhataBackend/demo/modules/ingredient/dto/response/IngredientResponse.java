package com.dukanKhataBackend.demo.modules.ingredient.dto.response;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import lombok.Builder;

import java.io.Serializable;
import java.time.Instant;

@Builder
public record IngredientResponse(

        Long id,

        Long businessId,

        String name,

        BaseUnit baseUnit,

        boolean active,

        Instant createdAt,

        Instant updatedAt

) implements Serializable {
    private static final long serialVersionUID = 1L;
}