package com.dukanKhataBackend.demo.modules.inventory.service;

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

import java.util.Optional;

public interface InventoryService {

    // Initialize inventory

    InventoryItemResponse initializeInventory(

            Long businessId,

            InitializeInventoryRequest request

    );

    // Enable or disable ingredient inventory tracking

    Optional<InventoryItemResponse> updateIngredientTracking(

            Long businessId,

            Long ingredientId,

            UpdateIngredientTrackingRequest request

    );

    // Manual stock adjustment

    InventoryItemResponse adjustStock(

            Long businessId,

            Long inventoryItemId,

            StockAdjustmentRequest request

    );

    // Record stock wastage or damage

    InventoryItemResponse recordStockLoss(

            Long businessId,

            Long inventoryItemId,

            StockLossRequest request

    );

    // Update minimum stock level

    InventoryItemResponse updateMinimumStock(

            Long businessId,

            Long inventoryItemId,

            UpdateMinimumStockRequest request

    );

    // Get inventory item by ID

    InventoryItemResponse getInventoryItem(

            Long businessId,

            Long inventoryItemId

    );

    // Get inventory using ingredient ID

    Optional<InventoryItemResponse> getIngredientInventory(

            Long businessId,

            Long ingredientId

    );

    // Get inventory using product ID

    Optional<InventoryItemResponse> getProductInventory(

            Long businessId,

            Long productId

    );

    // Get inventory with filters and pagination

    InventoryPageResponse<InventoryItemResponse>
    getInventory(

            Long businessId,

            InventoryFilterRequest filter

    );

    // Get low-stock inventory

    InventoryPageResponse<InventoryItemResponse>
    getLowStockItems(

            Long businessId,

            InventoryFilterRequest filter

    );

    // Get inventory summary

    InventorySummaryResponse getInventorySummary(

            Long businessId

    );

    // Get stock movement history

    InventoryPageResponse<StockMovementResponse>
    getStockMovements(

            Long businessId,

            StockMovementFilterRequest filter

    );

    // Get stock movement by ID

    StockMovementResponse getStockMovement(

            Long businessId,

            Long movementId

    );

}
