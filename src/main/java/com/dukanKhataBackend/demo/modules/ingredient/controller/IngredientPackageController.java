package com.dukanKhataBackend.demo.modules.ingredient.controller;

import com.dukanKhataBackend.demo.common.response.ApiResponse;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientPackageResponse;

import com.dukanKhataBackend.demo.modules.ingredient.service.IngredientPackageService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping(
        "/api/v1/businesses/{businessId}" +
                "/ingredients/{ingredientId}/packages"
)
public class IngredientPackageController {

    private final IngredientPackageService packageService;

    // Create package

    @PostMapping
    public ResponseEntity<ApiResponse<IngredientPackageResponse>>
    createPackage(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long ingredientId,
            @Valid @RequestBody CreateIngredientPackageRequest request
    ) {

        IngredientPackageResponse response =
                packageService.createPackage(
                        businessId,
                        ingredientId,
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Ingredient package created successfully",
                        response
                ));
    }

    // Get all packages

    @GetMapping
    public ResponseEntity<ApiResponse<List<IngredientPackageResponse>>>
    getAllPackages(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long ingredientId,
            @RequestParam(required = false) Boolean active
    ) {

        List<IngredientPackageResponse> response =
                packageService.getAllPackages(
                        businessId,
                        ingredientId,
                        active
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Ingredient packages retrieved successfully",
                        response
                )
        );
    }

    // Get package by ID

    @GetMapping("/{packageId}")
    public ResponseEntity<ApiResponse<IngredientPackageResponse>>
    getPackageById(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long ingredientId,
            @PathVariable @Positive Long packageId
    ) {

        IngredientPackageResponse response =
                packageService.getPackageById(
                        businessId,
                        ingredientId,
                        packageId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Ingredient package retrieved successfully",
                        response
                )
        );
    }

    // Update package

    @PutMapping("/{packageId}")
    public ResponseEntity<ApiResponse<IngredientPackageResponse>>
    updatePackage(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long ingredientId,
            @PathVariable @Positive Long packageId,
            @Valid @RequestBody UpdateIngredientPackageRequest request
    ) {

        IngredientPackageResponse response =
                packageService.updatePackage(
                        businessId,
                        ingredientId,
                        packageId,
                        request
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Ingredient package updated successfully",
                        response
                )
        );
    }

    // Archive package

    @PatchMapping("/{packageId}/archive")
    public ResponseEntity<ApiResponse<IngredientPackageResponse>>
    archivePackage(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long ingredientId,
            @PathVariable @Positive Long packageId
    ) {

        IngredientPackageResponse response =
                packageService.archivePackage(
                        businessId,
                        ingredientId,
                        packageId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Ingredient package archived successfully",
                        response
                )
        );
    }

    // Restore package

    @PatchMapping("/{packageId}/restore")
    public ResponseEntity<ApiResponse<IngredientPackageResponse>>
    restorePackage(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long ingredientId,
            @PathVariable @Positive Long packageId
    ) {

        IngredientPackageResponse response =
                packageService.restorePackage(
                        businessId,
                        ingredientId,
                        packageId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Ingredient package restored successfully",
                        response
                )
        );
    }
}
