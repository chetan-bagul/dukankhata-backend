package com.dukanKhataBackend.demo.modules.recipe.service;

import com.dukanKhataBackend.demo.modules.recipe.dto.request.CreateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.UpdateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipePreviewRequest;

import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipePreviewResponse;

import java.util.List;

public interface RecipeService {

    // Calculate recipe without saving database records

    RecipePreviewResponse previewRecipe(
            Long businessId,
            Long productId,
            RecipePreviewRequest request
    );

    // Create a new active recipe

    RecipeResponse createRecipe(
            Long businessId,
            Long productId,
            CreateRecipeRequest request
    );

    // Update recipe by creating a new version

    RecipeResponse updateRecipe(
            Long businessId,
            Long productId,
            UpdateRecipeRequest request
    );

    // Retrieve current active recipe

    RecipeResponse getActiveRecipe(
            Long businessId,
            Long productId
    );

    // Retrieve a specific recipe version using recipe ID

    RecipeResponse getRecipeById(
            Long businessId,
            Long productId,
            Long recipeId
    );

    // Retrieve complete recipe version history

    List<RecipeResponse> getRecipeHistory(
            Long businessId,
            Long productId
    );

    // Archive the current recipe

    RecipeResponse archiveRecipe(
            Long businessId,
            Long productId,
            Integer expectedVersion
    );
}
