package com.dukanKhataBackend.demo.modules.recipe.controller;

import com.dukanKhataBackend.demo.common.response.ApiResponse;

import com.dukanKhataBackend.demo.modules.recipe.dto.request.CreateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.UpdateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipePreviewRequest;

import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipePreviewResponse;

import com.dukanKhataBackend.demo.modules.recipe.service.RecipeService;

import com.dukanKhataBackend.demo.modules.product.service.ProductRecipeService;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.UpdateRecipeConfigurationRequest;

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
                "/products/{productId}/recipes"
)
public class RecipeController {

    private final RecipeService recipeService;
    private final ProductRecipeService productRecipeService;

    @PutMapping("/configuration")
    public ResponseEntity<ApiResponse<RecipeResponse>> updateConfiguration(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long productId,
            @Valid @RequestBody UpdateRecipeConfigurationRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Recipe configuration updated successfully",
                productRecipeService.update(businessId, productId, request)));
    }



    // =====================================================
    // 1. PREVIEW RECIPE CALCULATION
    // =====================================================

    @PostMapping("/preview")
    public ResponseEntity<ApiResponse<RecipePreviewResponse>>
    previewRecipe(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long productId,
            @Valid @RequestBody RecipePreviewRequest request
    ) {

        RecipePreviewResponse response =
                recipeService.previewRecipe(
                        businessId,
                        productId,
                        request
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Recipe calculated successfully",
                        response
                )
        );
    }


    // =====================================================
    // 2. CREATE RECIPE
    // =====================================================

    @PostMapping
    public ResponseEntity<ApiResponse<RecipeResponse>>
    createRecipe(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long productId,
            @Valid @RequestBody CreateRecipeRequest request
    ) {

        RecipeResponse response =
                recipeService.createRecipe(
                        businessId,
                        productId,
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Recipe created successfully",
                        response
                ));
    }


    // =====================================================
    // 3. GET ACTIVE RECIPE
    // =====================================================

    @GetMapping("/active")
    public ResponseEntity<ApiResponse<RecipeResponse>>
    getActiveRecipe(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long productId
    ) {

        RecipeResponse response =
                recipeService.getActiveRecipe(
                        businessId,
                        productId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Active recipe retrieved successfully",
                        response
                )
        );
    }


    // =====================================================
    // 4. GET RECIPE HISTORY
    // =====================================================

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<List<RecipeResponse>>>
    getRecipeHistory(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long productId
    ) {

        List<RecipeResponse> response =
                recipeService.getRecipeHistory(
                        businessId,
                        productId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Recipe history retrieved successfully",
                        response
                )
        );
    }


    // =====================================================
    // 5. GET RECIPE BY ID
    // =====================================================

    @GetMapping("/{recipeId}")
    public ResponseEntity<ApiResponse<RecipeResponse>>
    getRecipeById(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long productId,
            @PathVariable @Positive Long recipeId
    ) {

        RecipeResponse response =
                recipeService.getRecipeById(
                        businessId,
                        productId,
                        recipeId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Recipe retrieved successfully",
                        response
                )
        );
    }


    // =====================================================
    // 6. UPDATE ACTIVE RECIPE
    // =====================================================

    @PutMapping("/active")
    public ResponseEntity<ApiResponse<RecipeResponse>>
    updateRecipe(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long productId,
            @Valid @RequestBody UpdateRecipeRequest request
    ) {

        RecipeResponse response =
                recipeService.updateRecipe(
                        businessId,
                        productId,
                        request
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "New recipe version created successfully",
                        response
                )
        );
    }


    // =====================================================
    // 7. ARCHIVE ACTIVE RECIPE
    // =====================================================

    @PatchMapping("/active/archive")
    public ResponseEntity<ApiResponse<RecipeResponse>>
    archiveRecipe(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long productId,
            @RequestParam @Positive Integer expectedVersion
    ) {

        RecipeResponse response =
                recipeService.archiveRecipe(
                        businessId,
                        productId,
                        expectedVersion
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Recipe archived successfully",
                        response
                )
        );
    }
}