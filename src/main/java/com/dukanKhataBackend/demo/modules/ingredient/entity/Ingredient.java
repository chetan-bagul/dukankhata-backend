
package com.dukanKhataBackend.demo.modules.ingredient.entity;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import jakarta.persistence.*;

import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "ingredients",
        schema = "dukan_khata"
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Ingredient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;


    @Column(
            name = "business_id",
            nullable = false,
            updatable = false
    )
    private Long businessId;


    @Column(
            nullable = false,
            length = 150
    )
    private String name;


    @Enumerated(EnumType.STRING)
    @Column(
            name = "base_unit",
            nullable = false,
            length = 20,
            updatable = false
    )
    private BaseUnit baseUnit;


    @Builder.Default
    @Column(
            nullable = false
    )
    private boolean active = true;


    // ==========================================
    // Part 12.3: Optional inventory tracking
    // ==========================================

    @Builder.Default
    @Column(
            name = "inventory_tracking_enabled",
            nullable = false
    )
    private boolean inventoryTrackingEnabled = false;


    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;


    @Column(
            name = "updated_at",
            nullable = false
    )
    private Instant updatedAt;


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
