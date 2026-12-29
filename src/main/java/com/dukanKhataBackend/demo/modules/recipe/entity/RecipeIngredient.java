package com.dukanKhataBackend.demo.modules.recipe.entity;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.recipe.enums.MeasurementUnit;

import jakarta.persistence.*;

import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "recipe_ingredients",
        schema = "dukan_khata"
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecipeIngredient {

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
            name = "recipe_id",
            nullable = false,
            updatable = false
    )
    private Long recipeId;

    @Column(
            name = "ingredient_id",
            nullable = false,
            updatable = false
    )
    private Long ingredientId;

    @Column(
            name = "package_id",
            updatable = false
    )
    private Long packageId;

    @Column(
            nullable = false,
            precision = 14,
            scale = 3,
            updatable = false
    )
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "measurement_unit",
            nullable = false,
            length = 20,
            updatable = false
    )
    private MeasurementUnit measurementUnit;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "base_unit",
            nullable = false,
            length = 20,
            updatable = false
    )
    private BaseUnit baseUnit;

    @Column(
            name = "conversion_factor",
            nullable = false,
            precision = 14,
            scale = 3,
            updatable = false
    )
    private BigDecimal conversionFactor;

    @Column(
            name = "normalized_quantity",
            nullable = false,
            precision = 14,
            scale = 3,
            updatable = false
    )
    private BigDecimal normalizedQuantity;

    @Column(
            name = "ingredient_name_snapshot",
            nullable = false,
            length = 150,
            updatable = false
    )
    private String ingredientNameSnapshot;

    @Column(
            name = "package_name_snapshot",
            length = 100,
            updatable = false
    )
    private String packageNameSnapshot;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {

        this.createdAt = Instant.now();
    }
}