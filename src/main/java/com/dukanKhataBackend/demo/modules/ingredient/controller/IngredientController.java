package com.dukanKhataBackend.demo.modules.ingredient.controller;

import com.dukanKhataBackend.demo.common.response.ApiResponse;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientResponse;

import com.dukanKhataBackend.demo.modules.ingredient.service.IngredientService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/businesses/{businessId}/ingredients")
public class IngredientController {

    private final IngredientService ingredientService;

    // Create ingredient

    @PostMapping
    public ResponseEntity<ApiResponse<IngredientResponse>>
    createIngredient(
            @PathVariable @Positive Long businessId,
            @Valid @RequestBody CreateIngredientRequest request
    ) {

        IngredientResponse response =
                ingredientService.createIngredient(
                        businessId,
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Ingredient created successfully",
                        response
                ));
    }

    // Get all ingredients

    @GetMapping
    public ResponseEntity<ApiResponse<List<IngredientResponse>>>
    getAllIngredients(
            @PathVariable @Positive Long businessId,
            @RequestParam(required = false) Boolean active
    ) {

        List<IngredientResponse> response =
                ingredientService.getAllIngredients(
                        businessId,
                        active
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Ingredients retrieved successfully",
                        response
                )
        );
    }

    // Get ingredient by ID

    @GetMapping("/{ingredientId}")
    public ResponseEntity<ApiResponse<IngredientResponse>>
    getIngredientById(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long ingredientId
    ) {

        IngredientResponse response =
                ingredientService.getIngredientById(
                        businessId,
                        ingredientId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Ingredient retrieved successfully",
                        response
                )
        );
    }

    // Update ingredient

    @PutMapping("/{ingredientId}")
    public ResponseEntity<ApiResponse<IngredientResponse>>
    updateIngredient(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long ingredientId,
            @Valid @RequestBody UpdateIngredientRequest request
    ) {

        IngredientResponse response =
                ingredientService.updateIngredient(
                        businessId,
                        ingredientId,
                        request
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Ingredient updated successfully",
                        response
                )
        );
    }

    // Archive ingredient

    @PatchMapping("/{ingredientId}/archive")
    public ResponseEntity<ApiResponse<IngredientResponse>>
    archiveIngredient(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long ingredientId
    ) {

        IngredientResponse response =
                ingredientService.archiveIngredient(
                        businessId,
                        ingredientId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Ingredient archived successfully",
                        response
                )
        );
    }

    // Restore ingredient

    @PatchMapping("/{ingredientId}/restore")
    public ResponseEntity<ApiResponse<IngredientResponse>>
    restoreIngredient(
            @PathVariable @Positive Long businessId,
            @PathVariable @Positive Long ingredientId
    ) {

        IngredientResponse response =
                ingredientService.restoreIngredient(
                        businessId,
                        ingredientId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Ingredient restored successfully",
                        response
                )
        );
    }
}
