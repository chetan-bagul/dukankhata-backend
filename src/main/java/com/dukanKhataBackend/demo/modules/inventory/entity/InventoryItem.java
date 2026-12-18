
package com.dukanKhataBackend.demo.modules.inventory.entity;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.inventory.enums.InventoryItemType;

import jakarta.persistence.*;

import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "inventory_items",
        schema = "dukan_khata"
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryItem {

    // ==========================================
    // Primary key
    // ==========================================

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;


    // ==========================================
    // Business ownership
    // ==========================================

    @Column(
            name = "business_id",
            nullable = false,
            updatable = false
    )
    @Setter(AccessLevel.NONE)
    private Long businessId;


    // ==========================================
    // Inventory item classification
    // ==========================================

    @Enumerated(EnumType.STRING)
    @Column(
            name = "item_type",
            nullable = false,
            length = 20,
            updatable = false
    )
    @Setter(AccessLevel.NONE)
    private InventoryItemType itemType;


    // ==========================================
    // Ingredient reference
    // ==========================================

    @Column(
            name = "ingredient_id",
            updatable = false
    )
    @Setter(AccessLevel.NONE)
    private Long ingredientId;


    // ==========================================
    // Product reference
    // ==========================================

    @Column(
            name = "product_id",
            updatable = false
    )
    @Setter(AccessLevel.NONE)
    private Long productId;


    // ==========================================
    // Measurement unit
    // ==========================================

    @Enumerated(EnumType.STRING)
    @Column(
            name = "base_unit",
            nullable = false,
            length = 20,
            updatable = false
    )
    @Setter(AccessLevel.NONE)
    private BaseUnit baseUnit;


    // ==========================================
    // Available stock quantity
    // ==========================================

    @Builder.Default
    @Column(
            name = "current_quantity",
            nullable = false,
            precision = 18,
            scale = 3
    )
    private BigDecimal currentQuantity =
            BigDecimal.ZERO;


    // ==========================================
    // Weighted-average cost per base unit
    // ==========================================

    @Builder.Default
    @Column(
            name = "average_unit_cost",
            nullable = false,
            precision = 20,
            scale = 8
    )
    private BigDecimal averageUnitCost =
            BigDecimal.ZERO;


    // ==========================================
    // Low-stock threshold
    // ==========================================

    @Builder.Default
    @Column(
            name = "minimum_stock_level",
            nullable = false,
            precision = 18,
            scale = 3
    )
    private BigDecimal minimumStockLevel =
            BigDecimal.ZERO;


    // ==========================================
    // Optimistic locking
    // ==========================================

    @Version
    @Column(
            name = "version",
            nullable = false
    )
    @Setter(AccessLevel.NONE)
    private Long version;


    // ==========================================
    // Audit timestamps
    // ==========================================

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    @Setter(AccessLevel.NONE)
    private Instant createdAt;


    @Column(
            name = "updated_at",
            nullable = false
    )
    @Setter(AccessLevel.NONE)
    private Instant updatedAt;


    // ==========================================
    // Entity lifecycle callbacks
    // ==========================================

    @PrePersist
    protected void onCreate() {

        Instant now = Instant.now();

        this.createdAt = now;
        this.updatedAt = now;
    }


    @PreUpdate
    protected void onUpdate() {

        this.updatedAt = Instant.now();
    }
}
