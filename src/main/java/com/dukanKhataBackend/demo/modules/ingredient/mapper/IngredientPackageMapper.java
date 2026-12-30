package com.dukanKhataBackend.demo.modules.ingredient.mapper;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientPackageResponse;
import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;

import org.springframework.stereotype.Component;

import java.math.RoundingMode;
import java.util.List;

@Component
public class IngredientPackageMapper {

    // Convert package request into a new entity

    public IngredientPackage toEntity(
            CreateIngredientPackageRequest request,
            Ingredient ingredient
    ) {

        return IngredientPackage.builder()
                .businessId(ingredient.getBusinessId())
                .ingredientId(ingredient.getId())
                .packageName(request.packageName().strip())
                .quantityPerPackage(
                        request.quantityPerPackage()
                                .setScale(3, RoundingMode.UNNECESSARY)
                )
                .baseUnit(ingredient.getBaseUnit())
                .active(true)
                .build();
    }

    // Update an existing package configuration

    public void updateEntity(
            IngredientPackage ingredientPackage,
            UpdateIngredientPackageRequest request
    ) {

        ingredientPackage.setPackageName(
                request.packageName().strip()
        );

        ingredientPackage.setQuantityPerPackage(
                request.quantityPerPackage()
                        .setScale(3, RoundingMode.UNNECESSARY)
        );
    }

    // Convert package entity into response DTO

    public IngredientPackageResponse toResponse(
            IngredientPackage ingredientPackage
    ) {

        return IngredientPackageResponse.builder()
                .id(ingredientPackage.getId())
                .businessId(ingredientPackage.getBusinessId())
                .ingredientId(ingredientPackage.getIngredientId())
                .packageName(ingredientPackage.getPackageName())
                .quantityPerPackage(
                        ingredientPackage.getQuantityPerPackage()
                )
                .baseUnit(ingredientPackage.getBaseUnit())
                .active(ingredientPackage.isActive())
                .createdAt(ingredientPackage.getCreatedAt())
                .updatedAt(ingredientPackage.getUpdatedAt())
                .build();
    }

    // Convert multiple packages into response DTOs

    public List<IngredientPackageResponse> toResponseList(
            List<IngredientPackage> ingredientPackages
    ) {

        return ingredientPackages.stream()
                .map(this::toResponse)
                .toList();
    }
}
