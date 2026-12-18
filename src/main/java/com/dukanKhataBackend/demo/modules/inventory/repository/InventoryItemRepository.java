
package com.dukanKhataBackend.demo.modules.inventory.repository;

import com.dukanKhataBackend.demo.modules.inventory.entity.InventoryItem;
import com.dukanKhataBackend.demo.modules.inventory.enums.InventoryItemType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryItemRepository
        extends JpaRepository<InventoryItem, Long> {


    // ==========================================
    // 1. Business-specific inventory lookup
    // ==========================================

    Optional<InventoryItem> findByIdAndBusinessId(
            Long id,
            Long businessId
    );


    // ==========================================
    // 2. Ingredient inventory lookup
    // ==========================================

    Optional<InventoryItem> findByBusinessIdAndIngredientId(
            Long businessId,
            Long ingredientId
    );


    // ==========================================
    // 3. Product inventory lookup
    // ==========================================

    Optional<InventoryItem> findByBusinessIdAndProductId(
            Long businessId,
            Long productId
    );


    // ==========================================
    // 4. Check existing ingredient inventory
    // ==========================================

    boolean existsByBusinessIdAndIngredientId(
            Long businessId,
            Long ingredientId
    );


    // ==========================================
    // 5. Check existing product inventory
    // ==========================================

    boolean existsByBusinessIdAndProductId(
            Long businessId,
            Long productId
    );


    // ==========================================
    // 6. Get all business inventory
    //    with pagination
    // ==========================================

    Page<InventoryItem> findAllByBusinessId(
            Long businessId,
            Pageable pageable
    );


    // ==========================================
    // 7. Filter inventory by item type
    // ==========================================

    Page<InventoryItem> findAllByBusinessIdAndItemType(
            Long businessId,
            InventoryItemType itemType,
            Pageable pageable
    );


    // ==========================================
    // 8. Count total inventory items
    // ==========================================

    long countByBusinessId(
            Long businessId
    );


    // ==========================================
    // 9. Count inventory items by type
    // ==========================================

    long countByBusinessIdAndItemType(
            Long businessId,
            InventoryItemType itemType
    );


    // ==========================================
    // 10. Find low-stock inventory items
    //
    // Exclude inactive ingredients and ingredients
    // whose inventory tracking is disabled.
    // ==========================================

    @Query("""
            SELECT i
            FROM InventoryItem i
            WHERE i.businessId = :businessId
            AND i.currentQuantity <= i.minimumStockLevel
            AND (
                EXISTS (
                    SELECT p.id
                    FROM Product p
                    WHERE p.id = i.productId
                    AND p.businessId = i.businessId
                    AND p.active = true
                    AND p.trackingType =
                        com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType.QUANTITY_BASED
                )

                OR EXISTS (
                    SELECT ing.id
                    FROM Ingredient ing
                    WHERE ing.id = i.ingredientId
                    AND ing.businessId = i.businessId
                    AND ing.active = true
                    AND ing.inventoryTrackingEnabled = true
                )
            )
            """)
    Page<InventoryItem> findLowStockItems(
            @Param("businessId") Long businessId,
            Pageable pageable
    );


    // ==========================================
    // 11. Count low-stock inventory items
    // ==========================================

    @Query("""
            SELECT COUNT(i)
            FROM InventoryItem i
            WHERE i.businessId = :businessId
            AND i.currentQuantity <= i.minimumStockLevel
            AND (
                EXISTS (
                    SELECT p.id
                    FROM Product p
                    WHERE p.id = i.productId
                    AND p.businessId = i.businessId
                    AND p.active = true
                    AND p.trackingType =
                        com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType.QUANTITY_BASED
                )

                OR EXISTS (
                    SELECT ing.id
                    FROM Ingredient ing
                    WHERE ing.id = i.ingredientId
                    AND ing.businessId = i.businessId
                    AND ing.active = true
                    AND ing.inventoryTrackingEnabled = true
                )
            )
            """)
    long countLowStockItems(
            @Param("businessId") Long businessId
    );


    // ==========================================
    // 12. Find out-of-stock inventory items
    // ==========================================

    @Query("""
            SELECT i
            FROM InventoryItem i
            WHERE i.businessId = :businessId
            AND i.currentQuantity = 0
            AND (
                EXISTS (
                    SELECT p.id
                    FROM Product p
                    WHERE p.id = i.productId
                    AND p.businessId = i.businessId
                    AND p.active = true
                    AND p.trackingType =
                        com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType.QUANTITY_BASED
                )

                OR EXISTS (
                    SELECT ing.id
                    FROM Ingredient ing
                    WHERE ing.id = i.ingredientId
                    AND ing.businessId = i.businessId
                    AND ing.active = true
                    AND ing.inventoryTrackingEnabled = true
                )
            )
            """)
    Page<InventoryItem> findOutOfStockItems(
            @Param("businessId") Long businessId,
            Pageable pageable
    );


    // ==========================================
    // 13. Calculate total inventory valuation
    //
    // Current quantity multiplied by average
    // cost per base unit.
    //
    // Returns zero when inventory is empty.
    // ==========================================

    @Query("""
            SELECT COALESCE(
                SUM(i.currentQuantity * i.averageUnitCost),
                0
            )
            FROM InventoryItem i
            WHERE i.businessId = :businessId
            AND (
                EXISTS (
                    SELECT p.id
                    FROM Product p
                    WHERE p.id = i.productId
                    AND p.businessId = i.businessId
                    AND p.active = true
                    AND p.trackingType =
                        com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType.QUANTITY_BASED
                )

                OR EXISTS (
                    SELECT ing.id
                    FROM Ingredient ing
                    WHERE ing.id = i.ingredientId
                    AND ing.businessId = i.businessId
                    AND ing.active = true
                    AND ing.inventoryTrackingEnabled = true
                )
            )
            """)
    java.math.BigDecimal calculateTotalInventoryValue(
            @Param("businessId") Long businessId
    );


    // Batch lookup for movement history: never fetch another business's items.
    List<InventoryItem> findAllByBusinessIdAndIdIn(
            Long businessId, Collection<Long> ids);

    // Filters are applied in the database BEFORE pagination.
    @Query("""
            SELECT i FROM InventoryItem i
            WHERE i.businessId = :businessId
            AND (:itemType IS NULL OR i.itemType = :itemType)
            AND (:lowStockOnly = false OR i.currentQuantity <= i.minimumStockLevel)
            AND (:outOfStockOnly = false OR i.currentQuantity = 0)
            AND (
                (:lowStockOnly = false AND :outOfStockOnly = false)
                OR
            """ + OPERATIONAL_ITEM + ")")
    Page<InventoryItem> findFilteredInventory(
            @Param("businessId") Long businessId,
            @Param("itemType") InventoryItemType itemType,
            @Param("lowStockOnly") boolean lowStockOnly,
            @Param("outOfStockOnly") boolean outOfStockOnly,
            Pageable pageable);

    // One SQL statement provides a consistent operational summary.
    @Query("""
            SELECT i.itemType AS itemType,
                   COUNT(i) AS itemCount,
                   SUM(CASE WHEN i.currentQuantity <= i.minimumStockLevel THEN 1 ELSE 0 END) AS lowStockCount,
                   SUM(CASE WHEN i.currentQuantity = 0 THEN 1 ELSE 0 END) AS outOfStockCount,
                   SUM(i.currentQuantity * i.averageUnitCost) AS totalValue
            FROM InventoryItem i
            WHERE i.businessId = :businessId AND
            """ + OPERATIONAL_ITEM + " GROUP BY i.itemType")
    List<InventoryTotals> summarizeOperationalInventory(
            @Param("businessId") Long businessId);

    interface InventoryTotals {
        InventoryItemType getItemType();
        Long getItemCount();
        Long getLowStockCount();
        Long getOutOfStockCount();
        BigDecimal getTotalValue();
    }

    String OPERATIONAL_ITEM = """
            (
                EXISTS (
                    SELECT ing.id FROM Ingredient ing
                    WHERE ing.id = i.ingredientId
                    AND ing.businessId = i.businessId
                    AND ing.active = true
                    AND ing.inventoryTrackingEnabled = true
                )
                OR EXISTS (
                    SELECT p.id FROM Product p
                    WHERE p.id = i.productId
                    AND p.businessId = i.businessId
                    AND p.active = true
                    AND p.trackingType =
                        com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType.QUANTITY_BASED
                )
            )
            """;
}
