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


    // =====================================================
    // 1. INITIALIZE INVENTORY
    // =====================================================

    InventoryItemResponse initializeInventory(

            Long businessId,

            InitializeInventoryRequest request

    );


    // =====================================================
    // 2. ENABLE OR DISABLE INGREDIENT INVENTORY TRACKING
    // =====================================================

    Optional<InventoryItemResponse> updateIngredientTracking(

            Long businessId,

            Long ingredientId,

            UpdateIngredientTrackingRequest request

    );


    // =====================================================
    // 3. MANUAL STOCK ADJUSTMENT
    // =====================================================

    InventoryItemResponse adjustStock(

            Long businessId,

            Long inventoryItemId,

            StockAdjustmentRequest request

    );


    // =====================================================
    // 4. RECORD STOCK WASTAGE OR DAMAGE
    // =====================================================

    InventoryItemResponse recordStockLoss(

            Long businessId,

            Long inventoryItemId,

            StockLossRequest request

    );


    // =====================================================
    // 5. UPDATE MINIMUM STOCK LEVEL
    // =====================================================

    InventoryItemResponse updateMinimumStock(

            Long businessId,

            Long inventoryItemId,

            UpdateMinimumStockRequest request

    );


    // =====================================================
    // 6. GET INVENTORY ITEM BY ID
    // =====================================================

    InventoryItemResponse getInventoryItem(

            Long businessId,

            Long inventoryItemId

    );


    // =====================================================
    // 7. GET INVENTORY USING INGREDIENT ID
    // =====================================================

    Optional<InventoryItemResponse> getIngredientInventory(

            Long businessId,

            Long ingredientId

    );


    // =====================================================
    // 8. GET INVENTORY USING PRODUCT ID
    // =====================================================

    Optional<InventoryItemResponse> getProductInventory(

            Long businessId,

            Long productId

    );


    // =====================================================
    // 9. GET INVENTORY WITH FILTERS AND PAGINATION
    // =====================================================

    InventoryPageResponse<InventoryItemResponse>
    getInventory(

            Long businessId,

            InventoryFilterRequest filter

    );


    // =====================================================
    // 10. GET LOW-STOCK INVENTORY
    // =====================================================

    InventoryPageResponse<InventoryItemResponse>
    getLowStockItems(

            Long businessId,

            InventoryFilterRequest filter

    );


    // =====================================================
    // 11. GET INVENTORY SUMMARY
    // =====================================================

    InventorySummaryResponse getInventorySummary(

            Long businessId

    );


    // =====================================================
    // 12. GET STOCK MOVEMENT HISTORY
    // =====================================================

    InventoryPageResponse<StockMovementResponse>
    getStockMovements(

            Long businessId,

            StockMovementFilterRequest filter

    );


    // =====================================================
    // 13. GET STOCK MOVEMENT BY ID
    // =====================================================

    StockMovementResponse getStockMovement(

            Long businessId,

            Long movementId

    );

}