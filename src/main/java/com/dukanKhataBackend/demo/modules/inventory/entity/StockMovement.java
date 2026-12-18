
package com.dukanKhataBackend.demo.modules.inventory.entity;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.inventory.enums.StockMovementType;

import jakarta.persistence.*;

import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "stock_movements",
        schema = "dukan_khata"
)
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class StockMovement {

    // ==========================================
    // Primary key
    // ==========================================

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;


    // ==========================================
    // Business ownership
    // ==========================================

    @Column(
            name = "business_id",
            nullable = false,
            updatable = false
    )
    private Long businessId;


    // ==========================================
    // Inventory item reference
    // ==========================================

    @Column(
            name = "inventory_item_id",
            nullable = false,
            updatable = false
    )
    private Long inventoryItemId;


    // ==========================================
    // Stock movement classification
    // ==========================================

    @Enumerated(EnumType.STRING)
    @Column(
            name = "movement_type",
            nullable = false,
            length = 40,
            updatable = false
    )
    private StockMovementType movementType;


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
    private BaseUnit baseUnit;


    // ==========================================
    // Signed movement quantity
    // ==========================================

    @Column(
            name = "quantity",
            nullable = false,
            precision = 18,
            scale = 3,
            updatable = false
    )
    private BigDecimal quantity;


    // ==========================================
    // Stock before movement
    // ==========================================

    @Column(
            name = "quantity_before",
            nullable = false,
            precision = 18,
            scale = 3,
            updatable = false
    )
    private BigDecimal quantityBefore;


    // ==========================================
    // Stock after movement
    // ==========================================

    @Column(
            name = "quantity_after",
            nullable = false,
            precision = 18,
            scale = 3,
            updatable = false
    )
    private BigDecimal quantityAfter;


    // ==========================================
    // Historical cost per base unit
    // ==========================================

    @Builder.Default
    @Column(
            name = "unit_cost",
            nullable = false,
            precision = 20,
            scale = 8,
            updatable = false
    )
    private BigDecimal unitCost =
            BigDecimal.ZERO;


    // ==========================================
    // Source transaction reference
    // ==========================================

    @Column(
            name = "reference_type",
            length = 50,
            updatable = false
    )
    private String referenceType;


    @Column(
            name = "reference_id",
            updatable = false
    )
    private Long referenceId;


    // ==========================================
    // Adjustment or wastage reason
    // ==========================================

    @Column(
            name = "reason",
            length = 500,
            updatable = false
    )
    private String reason;


    // ==========================================
    // Audit timestamp
    // ==========================================

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;


    // ==========================================
    // Entity lifecycle callback
    // ==========================================

    @PrePersist
    protected void onCreate() {

        this.createdAt = Instant.now();
    }
}
