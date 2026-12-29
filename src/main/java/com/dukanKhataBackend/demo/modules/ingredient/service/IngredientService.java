package com.dukanKhataBackend.demo.modules.ingredient.service;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientResponse;

import java.util.List;

public interface IngredientService {

    // Create ingredient

    IngredientResponse createIngredient(
            Long businessId,
            CreateIngredientRequest request
    );

    // Retrieve all ingredients with optional status filter

    List<IngredientResponse> getAllIngredients(
            Long businessId,
            Boolean active
    );

    // Retrieve a specific ingredient

    IngredientResponse getIngredientById(
            Long businessId,
            Long ingredientId
    );

    // Update ingredient

    IngredientResponse updateIngredient(
            Long businessId,
            Long ingredientId,
            UpdateIngredientRequest request
    );

    // Archive ingredient

    IngredientResponse archiveIngredient(
            Long businessId,
            Long ingredientId
    );

    // Restore ingredient

    IngredientResponse restoreIngredient(
            Long businessId,
            Long ingredientId
    );
}
