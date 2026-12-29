package com.dukanKhataBackend.demo.modules.recipe.entity;

import com.dukanKhataBackend.demo.modules.recipe.enums.BatchCalculationMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.ProductionLossMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.RecipeOutputMode;

import jakarta.persistence.*;

import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "product_recipes",
        schema = "dukan_khata"
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductRecipe {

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
            name = "product_id",
            nullable = false,
            updatable = false
    )
    private Long productId;

    @Builder.Default
    @Column(
            nullable = false,
            updatable = false
    )
    private Integer version = 1;

    @Column(
            name = "batch_unit",
            nullable = false,
            length = 50,
            updatable = false
    )
    private String batchUnit;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "output_mode",
            nullable = false,
            length = 30,
            updatable = false
    )
    private RecipeOutputMode outputMode;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(
            name = "loss_mode",
            nullable = false,
            length = 30,
            updatable = false
    )
    private ProductionLossMode lossMode =
            ProductionLossMode.NONE;

    @Column(
            name = "estimated_input_volume_ml",
            precision = 14,
            scale = 3,
            updatable = false
    )
    private BigDecimal estimatedInputVolumeMl;

    @Column(
            name = "loss_volume_ml",
            precision = 14,
            scale = 3,
            updatable = false
    )
    private BigDecimal lossVolumeMl;

    @Column(
            name = "loss_percentage",
            precision = 7,
            scale = 4,
            updatable = false
    )
    private BigDecimal lossPercentage;

    @Column(
            name = "manual_output_volume_ml",
            precision = 14,
            scale = 3,
            updatable = false
    )
    private BigDecimal manualOutputVolumeMl;

    @Column(
            name = "usable_output_volume_ml",
            precision = 14,
            scale = 3,
            updatable = false
    )
    private BigDecimal usableOutputVolumeMl;

    @Column(
            name = "serving_size_ml",
            precision = 14,
            scale = 3,
            updatable = false
    )
    private BigDecimal servingSizeMl;

    @Column(
            name = "servings_per_batch",
            nullable = false,
            updatable = false
    )
    private Integer servingsPerBatch;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "batch_calculation_mode",
            length = 30,
            updatable = false
    )
    private BatchCalculationMode batchCalculationMode;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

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