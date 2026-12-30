package com.dukanKhataBackend.demo.modules.ingredient.mapper;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientResponse;
import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class IngredientMapper {

    // Convert create request into a new ingredient entity

    public Ingredient toEntity(
            CreateIngredientRequest request,
            Long businessId
    ) {

        return Ingredient.builder()
                .businessId(businessId)
                .name(request.name().strip())
                .baseUnit(request.baseUnit())
                .active(true)
                .build();
    }

    // Update an existing ingredient

    public void updateEntity(
            Ingredient ingredient,
            UpdateIngredientRequest request
    ) {

        ingredient.setName(
                request.name().strip()
        );
    }

    // Convert ingredient entity into response DTO

    public IngredientResponse toResponse(
            Ingredient ingredient
    ) {

        return IngredientResponse.builder()
                .id(ingredient.getId())
                .businessId(ingredient.getBusinessId())
                .name(ingredient.getName())
                .baseUnit(ingredient.getBaseUnit())
                .active(ingredient.isActive())
                .createdAt(ingredient.getCreatedAt())
                .updatedAt(ingredient.getUpdatedAt())
                .build();
    }

    // Convert multiple ingredients into response DTOs

    public List<IngredientResponse> toResponseList(
            List<Ingredient> ingredients
    ) {

        return ingredients.stream()
                .map(this::toResponse)
                .toList();
    }
}
