package com.dukanKhataBackend.demo.modules.ingredient.entity;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import jakarta.persistence.*;

import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "ingredient_packages",
        schema = "dukan_khata"
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngredientPackage {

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
            name = "ingredient_id",
            nullable = false,
            updatable = false
    )
    private Long ingredientId;

    @Column(
            name = "package_name",
            nullable = false,
            length = 100
    )
    private String packageName;

    @Column(
            name = "quantity_per_package",
            nullable = false,
            precision = 14,
            scale = 3
    )
    private BigDecimal quantityPerPackage;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "base_unit",
            nullable = false,
            length = 20,
            updatable = false
    )
    private BaseUnit baseUnit;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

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