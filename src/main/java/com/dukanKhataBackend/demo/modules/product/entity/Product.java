package com.dukanKhataBackend.demo.modules.product.entity;

import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;

import jakarta.persistence.*;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "products", schema = "dukan_khata")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(name = "business_id", nullable = false, updatable = false)
    @Setter(AccessLevel.NONE)
    private Long businessId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "tracking_type", nullable = false, length = 30)
    private ProductTrackingType trackingType;

    @Column(name = "selling_unit", nullable = false, length = 50)
    private String sellingUnit;

    @Column(name = "selling_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal sellingPrice;

    @Column(name = "inventory_policy", length = 24, nullable = false)
    private String inventoryPolicy;

    @Column(name = "estimated_unit_cost", precision = 12, scale = 2)
    private BigDecimal estimatedUnitCost;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            schema = "dukan_khata",
            name = "cup_ingredients",
            joinColumns = @JoinColumn(name = "product_id"))
    @MapKeyColumn(name = "ingredient_id")
    @Column(name = "amount", precision = 15, scale = 3)
    @Builder.Default
    private java.util.Map<Long, BigDecimal> cupIngredients = new java.util.LinkedHashMap<>();

    void defaultPolicy() {
        if (inventoryPolicy == null)
            inventoryPolicy =
                    trackingType == ProductTrackingType.BATCH_BASED
                            ? "RECIPE_BASED"
                            : "PRODUCT_STOCK";
    }

    @Builder.Default
    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Setter(AccessLevel.NONE)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    @Setter(AccessLevel.NONE)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        defaultPolicy();

        Instant now = Instant.now();

        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {

        this.updatedAt = Instant.now();
    }
}
