package com.dukanKhataBackend.demo.modules.inventory.controller;

import com.dukanKhataBackend.demo.common.response.ApiResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.InitializeInventoryRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.InventoryFilterRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.StockAdjustmentRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.StockLossRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.StockMovementFilterRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.UpdateIngredientTrackingRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.UpdateMinimumStockRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryItemResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryPageResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventorySummaryResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.StockMovementResponse;
import com.dukanKhataBackend.demo.modules.inventory.enums.InventoryItemType;
import com.dukanKhataBackend.demo.modules.inventory.enums.StockMovementType;
import com.dukanKhataBackend.demo.modules.inventory.service.InventoryService;

import jakarta.persistence.OptimisticLockException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * HTTP entry point for the inventory module.
 *
 * Authentication and CSRF are handled by the existing SecurityConfig.
 * Ownership, calculations and transactions stay in InventoryService.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/businesses/{businessId}/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    // 1. Initialize opening stock for a tracked ingredient or quantity-based product.
    @PostMapping("/items")
    public ResponseEntity<ApiResponse<InventoryItemResponse>> initializeInventory(
            @PathVariable("businessId") @Positive Long businessId,
            @Valid @RequestBody InitializeInventoryRequest request) {

        InventoryItemResponse response = inventoryService.initializeInventory(businessId, request);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Inventory initialized successfully", response));
    }

    // 2. Enable, pause or resume ingredient inventory tracking.
    @PatchMapping("/ingredients/{ingredientId}/tracking")
    public ResponseEntity<ApiResponse<InventoryItemResponse>> updateIngredientTracking(
            @PathVariable("businessId") @Positive Long businessId,
            @PathVariable("ingredientId") @Positive Long ingredientId,
            @Valid @RequestBody UpdateIngredientTrackingRequest request) {

        // A never-tracked ingredient may have no inventory row. Null is intentional.
        InventoryItemResponse response = inventoryService
                .updateIngredientTracking(businessId, ingredientId, request)
                .orElse(null);

        return ResponseEntity.ok(ApiResponse.success(
                "Ingredient inventory tracking updated successfully", response));
    }

    // 3. Correct a physical stock count (not a purchase or sales transaction).
    @PostMapping("/items/{inventoryItemId}/adjustments")
    public ResponseEntity<ApiResponse<InventoryItemResponse>> adjustStock(
            @PathVariable("businessId") @Positive Long businessId,
            @PathVariable("inventoryItemId") @Positive Long inventoryItemId,
            @Valid @RequestBody StockAdjustmentRequest request) {

        InventoryItemResponse response = inventoryService.adjustStock(
                businessId, inventoryItemId, request);

        return ResponseEntity.ok(ApiResponse.success("Stock adjusted successfully", response));
    }

    // 4. Record wastage or damage with an audit reason.
    @PostMapping("/items/{inventoryItemId}/losses")
    public ResponseEntity<ApiResponse<InventoryItemResponse>> recordStockLoss(
            @PathVariable("businessId") @Positive Long businessId,
            @PathVariable("inventoryItemId") @Positive Long inventoryItemId,
            @Valid @RequestBody StockLossRequest request) {

        InventoryItemResponse response = inventoryService.recordStockLoss(
                businessId, inventoryItemId, request);

        return ResponseEntity.ok(ApiResponse.success("Stock loss recorded successfully", response));
    }

    // 5. Update the low-stock threshold without creating a movement.
    @PatchMapping("/items/{inventoryItemId}/minimum-stock")
    public ResponseEntity<ApiResponse<InventoryItemResponse>> updateMinimumStock(
            @PathVariable("businessId") @Positive Long businessId,
            @PathVariable("inventoryItemId") @Positive Long inventoryItemId,
            @Valid @RequestBody UpdateMinimumStockRequest request) {

        InventoryItemResponse response = inventoryService.updateMinimumStock(
                businessId, inventoryItemId, request);

        return ResponseEntity.ok(ApiResponse.success("Minimum stock updated successfully", response));
    }

    // 6. Retrieve one stock record by its inventory ID.
    @GetMapping("/items/{inventoryItemId}")
    public ResponseEntity<ApiResponse<InventoryItemResponse>> getInventoryItem(
            @PathVariable("businessId") @Positive Long businessId,
            @PathVariable("inventoryItemId") @Positive Long inventoryItemId) {

        InventoryItemResponse response = inventoryService.getInventoryItem(
                businessId, inventoryItemId);

        return ResponseEntity.ok(ApiResponse.success("Inventory item retrieved successfully", response));
    }

    // 7. Retrieve the stock record from an ingredient ID in the existing recipe UI.
    @GetMapping("/ingredients/{ingredientId}")
    public ResponseEntity<ApiResponse<InventoryItemResponse>> getIngredientInventory(
            @PathVariable("businessId") @Positive Long businessId,
            @PathVariable("ingredientId") @Positive Long ingredientId) {

        InventoryItemResponse response = inventoryService
                .getIngredientInventory(businessId, ingredientId)
                .orElse(null);

        String message = response == null
                ? "Ingredient inventory is not initialized"
                : "Ingredient inventory retrieved successfully";

        return ResponseEntity.ok(ApiResponse.success(message, response));
    }

    // 8. Retrieve the stock record from a product ID.
    @GetMapping("/products/{productId}")
    public ResponseEntity<ApiResponse<InventoryItemResponse>> getProductInventory(
            @PathVariable("businessId") @Positive Long businessId,
            @PathVariable("productId") @Positive Long productId) {

        InventoryItemResponse response = inventoryService
                .getProductInventory(businessId, productId)
                .orElse(null);

        String message = response == null
                ? "Product inventory is not initialized"
                : "Product inventory retrieved successfully";

        return ResponseEntity.ok(ApiResponse.success(message, response));
    }

    // 9. Retrieve paginated inventory with optional filters and safe sorting.
    @GetMapping("/items")
    public ResponseEntity<ApiResponse<InventoryPageResponse<InventoryItemResponse>>> getInventory(
            @PathVariable("businessId") @Positive Long businessId,
            @RequestParam(name = "itemType", required = false) InventoryItemType itemType,
            @RequestParam(name = "lowStockOnly", required = false) Boolean lowStockOnly,
            @RequestParam(name = "outOfStockOnly", required = false) Boolean outOfStockOnly,
            @RequestParam(name = "page", required = false) @Min(0) Integer page,
            @RequestParam(name = "size", required = false) @Min(1) @Max(100) Integer size,
            @RequestParam(name = "sortBy", required = false)
            @Pattern(regexp = "id|createdAt|updatedAt|currentQuantity") String sortBy,
            @RequestParam(name = "sortDirection", required = false)
            @Pattern(regexp = "ASC|DESC") String sortDirection) {

        InventoryFilterRequest filter = new InventoryFilterRequest(
                itemType, lowStockOnly, outOfStockOnly, page, size, sortBy, sortDirection);

        InventoryPageResponse<InventoryItemResponse> response =
                inventoryService.getInventory(businessId, filter);

        return ResponseEntity.ok(ApiResponse.success("Inventory retrieved successfully", response));
    }

    // 10. Retrieve only operational low-stock items (including zero stock).
    @GetMapping("/low-stock")
    public ResponseEntity<ApiResponse<InventoryPageResponse<InventoryItemResponse>>> getLowStockItems(
            @PathVariable("businessId") @Positive Long businessId,
            @RequestParam(name = "itemType", required = false) InventoryItemType itemType,
            @RequestParam(name = "outOfStockOnly", required = false) Boolean outOfStockOnly,
            @RequestParam(name = "page", required = false) @Min(0) Integer page,
            @RequestParam(name = "size", required = false) @Min(1) @Max(100) Integer size,
            @RequestParam(name = "sortBy", required = false)
            @Pattern(regexp = "id|createdAt|updatedAt|currentQuantity") String sortBy,
            @RequestParam(name = "sortDirection", required = false)
            @Pattern(regexp = "ASC|DESC") String sortDirection) {

        InventoryFilterRequest filter = new InventoryFilterRequest(
                itemType, true, outOfStockOnly, page, size, sortBy, sortDirection);

        InventoryPageResponse<InventoryItemResponse> response =
                inventoryService.getLowStockItems(businessId, filter);

        return ResponseEntity.ok(ApiResponse.success("Low-stock inventory retrieved successfully", response));
    }

    // 11. Retrieve aggregate counts and valuation of operational stock.
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<InventorySummaryResponse>> getInventorySummary(
            @PathVariable("businessId") @Positive Long businessId) {

        InventorySummaryResponse response = inventoryService.getInventorySummary(businessId);

        return ResponseEntity.ok(ApiResponse.success("Inventory summary retrieved successfully", response));
    }

    // 12. Retrieve paginated movement history with optional date and item filters.
    @GetMapping("/movements")
    public ResponseEntity<ApiResponse<InventoryPageResponse<StockMovementResponse>>> getStockMovements(
            @PathVariable("businessId") @Positive Long businessId,
            @RequestParam(name = "inventoryItemId", required = false)
            @Positive Long inventoryItemId,
            @RequestParam(name = "movementType", required = false) StockMovementType movementType,
            @RequestParam(name = "startDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(name = "endDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "page", required = false) @Min(0) Integer page,
            @RequestParam(name = "size", required = false) @Min(1) @Max(100) Integer size) {

        StockMovementFilterRequest filter = new StockMovementFilterRequest(
                inventoryItemId, movementType, startDate, endDate, page, size);

        // The service validates cross-field date constraints and applies date boundaries.
        InventoryPageResponse<StockMovementResponse> response =
                inventoryService.getStockMovements(businessId, filter);

        return ResponseEntity.ok(ApiResponse.success("Stock movements retrieved successfully", response));
    }

    // 13. Retrieve one immutable movement by ID.
    @GetMapping("/movements/{movementId}")
    public ResponseEntity<ApiResponse<StockMovementResponse>> getStockMovement(
            @PathVariable("businessId") @Positive Long businessId,
            @PathVariable("movementId") @Positive Long movementId) {

        StockMovementResponse response = inventoryService.getStockMovement(businessId, movementId);

        return ResponseEntity.ok(ApiResponse.success("Stock movement retrieved successfully", response));
    }

    // Inventory-specific optimistic-lock conflict response. Other modules are unaffected.
    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    public ResponseEntity<ApiResponse<Void>> handleOptimisticLockFailure() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.failure("Inventory has changed. Refresh the data and try again."));
    }
}
