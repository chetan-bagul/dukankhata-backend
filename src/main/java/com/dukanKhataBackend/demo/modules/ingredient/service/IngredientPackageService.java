package com.dukanKhataBackend.demo.modules.ingredient.service;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientPackageResponse;

import java.util.List;

public interface IngredientPackageService {

    // Create a package for an ingredient

    IngredientPackageResponse createPackage(
            Long businessId,
            Long ingredientId,
            CreateIngredientPackageRequest request
    );

    // Get all packages of an ingredient
    // Active status filter is optional

    List<IngredientPackageResponse> getAllPackages(
            Long businessId,
            Long ingredientId,
            Boolean active
    );

    // Get a specific ingredient package

    IngredientPackageResponse getPackageById(
            Long businessId,
            Long ingredientId,
            Long packageId
    );

    // Update package name and measurement

    IngredientPackageResponse updatePackage(
            Long businessId,
            Long ingredientId,
            Long packageId,
            UpdateIngredientPackageRequest request
    );

    // Archive an ingredient package

    IngredientPackageResponse archivePackage(
            Long businessId,
            Long ingredientId,
            Long packageId
    );

    // Restore an archived ingredient package

    IngredientPackageResponse restorePackage(
            Long businessId,
            Long ingredientId,
            Long packageId
    );
}
