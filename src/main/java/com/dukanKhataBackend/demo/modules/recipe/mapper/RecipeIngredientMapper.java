package com.dukanKhataBackend.demo.modules.recipe.mapper;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipeIngredientRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeIngredientResponse;
import com.dukanKhataBackend.demo.modules.recipe.entity.ProductRecipe;
import com.dukanKhataBackend.demo.modules.recipe.entity.RecipeIngredient;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Component
public class RecipeIngredientMapper {

    // Convert a validated ingredient request into an entity

    public RecipeIngredient toEntity(
            ProductRecipe recipe,
            RecipeIngredientRequest request,
            Ingredient ingredient,
            IngredientPackage ingredientPackage,
            BigDecimal conversionFactor,
            BigDecimal normalizedQuantity
    ) {

        return RecipeIngredient.builder()
                .businessId(recipe.getBusinessId())
                .recipeId(recipe.getId())
                .ingredientId(ingredient.getId())

                .packageId(
                        ingredientPackage == null
                                ? null
                                : ingredientPackage.getId()
                )

                .quantity(
                        request.quantity()
                                .setScale(3, RoundingMode.UNNECESSARY)
                )

                .measurementUnit(request.measurementUnit())
                .baseUnit(ingredient.getBaseUnit())
                .conversionFactor(conversionFactor)
                .normalizedQuantity(normalizedQuantity)

                .ingredientNameSnapshot(
                        ingredient.getName()
                )

                .packageNameSnapshot(
                        ingredientPackage == null
                                ? null
                                : ingredientPackage.getPackageName()
                )

                .build();
    }

    // Convert saved recipe ingredient into response DTO

    public RecipeIngredientResponse toResponse(
            RecipeIngredient recipeIngredient
    ) {

        return RecipeIngredientResponse.builder()
                .id(recipeIngredient.getId())
                .ingredientId(recipeIngredient.getIngredientId())

                .ingredientName(
                        recipeIngredient.getIngredientNameSnapshot()
                )

                .packageId(recipeIngredient.getPackageId())

                .packageName(
                        recipeIngredient.getPackageNameSnapshot()
                )

                .quantity(recipeIngredient.getQuantity())

                .measurementUnit(
                        recipeIngredient.getMeasurementUnit()
                )

                .baseUnit(recipeIngredient.getBaseUnit())

                .conversionFactor(
                        recipeIngredient.getConversionFactor()
                )

                .normalizedQuantity(
                        recipeIngredient.getNormalizedQuantity()
                )

                .build();
    }

    // Convert multiple recipe ingredients into response DTOs

    public List<RecipeIngredientResponse> toResponseList(
            List<RecipeIngredient> recipeIngredients
    ) {

        return recipeIngredients.stream()
                .map(this::toResponse)
                .toList();
    }

    // Convert validated ingredient data into a preview response
    // without creating a database entity

    public RecipeIngredientResponse toPreviewResponse(
            RecipeIngredientRequest request,
            Ingredient ingredient,
            IngredientPackage ingredientPackage,
            BigDecimal conversionFactor,
            BigDecimal normalizedQuantity
    ) {

        return RecipeIngredientResponse.builder()
                .id(null)
                .ingredientId(ingredient.getId())
                .ingredientName(ingredient.getName())

                .packageId(
                        ingredientPackage == null
                                ? null
                                : ingredientPackage.getId()
                )

                .packageName(
                        ingredientPackage == null
                                ? null
                                : ingredientPackage.getPackageName()
                )

                .quantity(request.quantity())
                .measurementUnit(request.measurementUnit())
                .baseUnit(ingredient.getBaseUnit())
                .conversionFactor(conversionFactor)
                .normalizedQuantity(normalizedQuantity)
                .build();
    }

    // Map calculated total ingredient requirements

    public RecipeIngredientResponse toTotalRequirementResponse(
            RecipeIngredientResponse ingredient,
            BigDecimal totalQuantity,
            BigDecimal totalNormalizedQuantity
    ) {

        return RecipeIngredientResponse.builder()
                .id(null)
                .ingredientId(ingredient.ingredientId())
                .ingredientName(ingredient.ingredientName())
                .packageId(ingredient.packageId())
                .packageName(ingredient.packageName())
                .quantity(totalQuantity)
                .measurementUnit(ingredient.measurementUnit())
                .baseUnit(ingredient.baseUnit())
                .conversionFactor(ingredient.conversionFactor())
                .normalizedQuantity(totalNormalizedQuantity)
                .build();
    }
}
