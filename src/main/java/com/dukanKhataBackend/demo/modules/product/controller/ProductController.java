
package com.dukanKhataBackend.demo.modules.product.controller;

import com.dukanKhataBackend.demo.common.response.ApiResponse;

import com.dukanKhataBackend.demo.modules.product.dto.request.CreateProductRequest;
import com.dukanKhataBackend.demo.modules.product.dto.request.UpdateProductRequest;
import com.dukanKhataBackend.demo.modules.product.dto.response.ProductResponse;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;
import com.dukanKhataBackend.demo.modules.product.service.ProductService;

import com.dukanKhataBackend.demo.modules.product.service.ProductRecipeService;
import com.dukanKhataBackend.demo.modules.product.dto.request.CreateProductWithRecipeRequest;
import com.dukanKhataBackend.demo.modules.product.dto.response.ProductWithRecipeResponse;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/businesses/{businessId}/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;
    private final ProductRecipeService productRecipeService;

    @PostMapping("/with-recipe")
    public ResponseEntity<ApiResponse<ProductWithRecipeResponse>> createWithRecipe(
            @PathVariable("businessId") Long businessId,
            @Valid @RequestBody CreateProductWithRecipeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Product and recipe created successfully", productRecipeService.create(businessId, request)));
    }



    // Create a new product
    @PostMapping
    public ResponseEntity<ApiResponse<ProductResponse>> createProduct(

            @PathVariable("businessId")
            Long businessId,

            @Valid @RequestBody
            CreateProductRequest request

    ) {

        ProductResponse response =
                productService.createProduct(
                        businessId,
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Product created successfully",
                        response
                ));

    }


    // Retrieve all products with optional filters
    @GetMapping
    public ResponseEntity<ApiResponse<List<ProductResponse>>> getAllProducts(

            @PathVariable("businessId")
            Long businessId,

            @RequestParam(
                    name = "trackingType",
                    required = false
            )
            ProductTrackingType trackingType,

            @RequestParam(
                    name = "active",
                    required = false
            )
            Boolean active

    ) {

        List<ProductResponse> response =
                productService.getAllProducts(
                        businessId,
                        trackingType,
                        active
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Products fetched successfully",
                        response
                )
        );

    }


    // Retrieve a specific product
    @GetMapping("/{productId}")
    public ResponseEntity<ApiResponse<ProductResponse>> getProductById(

            @PathVariable("businessId")
            Long businessId,

            @PathVariable("productId")
            Long productId

    ) {

        ProductResponse response =
                productService.getProductById(
                        businessId,
                        productId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Product fetched successfully",
                        response
                )
        );

    }


    // Update an existing product
    @PutMapping("/{productId}")
    public ResponseEntity<ApiResponse<ProductResponse>> updateProduct(

            @PathVariable("businessId")
            Long businessId,

            @PathVariable("productId")
            Long productId,

            @Valid @RequestBody
            UpdateProductRequest request

    ) {

        ProductResponse response =
                productService.updateProduct(
                        businessId,
                        productId,
                        request
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Product updated successfully",
                        response
                )
        );

    }


    // Archive a product
    @PatchMapping("/{productId}/archive")
    public ResponseEntity<ApiResponse<ProductResponse>> archiveProduct(

            @PathVariable("businessId")
            Long businessId,

            @PathVariable("productId")
            Long productId

    ) {

        ProductResponse response =
                productService.archiveProduct(
                        businessId,
                        productId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Product archived successfully",
                        response
                )
        );

    }


    // Restore an archived product
    @PatchMapping("/{productId}/restore")
    public ResponseEntity<ApiResponse<ProductResponse>> restoreProduct(

            @PathVariable("businessId")
            Long businessId,

            @PathVariable("productId")
            Long productId

    ) {

        ProductResponse response =
                productService.restoreProduct(
                        businessId,
                        productId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Product restored successfully",
                        response
                )
        );

    }

}
