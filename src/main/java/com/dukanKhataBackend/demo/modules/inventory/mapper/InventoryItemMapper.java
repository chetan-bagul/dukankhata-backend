package com.dukanKhataBackend.demo.modules.inventory.mapper;

import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryItemResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryPageResponse;

import com.dukanKhataBackend.demo.modules.inventory.entity.InventoryItem;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

import java.util.Objects;
import java.util.function.Function;

@Component
public class InventoryItemMapper {

    private static final int MONEY_SCALE = 2;

    private static final RoundingMode MONEY_ROUNDING =
            RoundingMode.HALF_UP;

    // Convert one inventory entity into a response DTO

    public InventoryItemResponse toResponse(

            InventoryItem inventoryItem,

            String itemName,

            boolean inventoryTrackingEnabled,

            boolean active

    ) {

        Objects.requireNonNull(
                inventoryItem,
                "Inventory item cannot be null"
        );

        Objects.requireNonNull(
                itemName,
                "Inventory item name cannot be null"
        );

        BigDecimal inventoryValue =
                calculateInventoryValue(inventoryItem);

        boolean lowStock = isLowStock(
                inventoryItem,
                inventoryTrackingEnabled,
                active
        );

        boolean outOfStock = isOutOfStock(
                inventoryItem,
                inventoryTrackingEnabled,
                active
        );

        return new InventoryItemResponse(

                inventoryItem.getId(),

                inventoryItem.getBusinessId(),

                inventoryItem.getItemType(),

                inventoryItem.getIngredientId(),

                inventoryItem.getProductId(),

                itemName,

                inventoryItem.getBaseUnit(),

                inventoryTrackingEnabled,

                active,

                inventoryItem.getCurrentQuantity(),

                inventoryItem.getAverageUnitCost(),

                inventoryItem.getMinimumStockLevel(),

                inventoryValue,

                lowStock,

                outOfStock,

                inventoryItem.getVersion(),

                inventoryItem.getCreatedAt(),

                inventoryItem.getUpdatedAt()
        );
    }

    // Calculate the current monetary value of stock

    public BigDecimal calculateInventoryValue(
            InventoryItem inventoryItem
    ) {

        return inventoryItem.getCurrentQuantity()

                .multiply(
                        inventoryItem.getAverageUnitCost()
                )

                .setScale(
                        MONEY_SCALE,
                        MONEY_ROUNDING
                );
    }

    // Check whether an operational item has low stock

    public boolean isLowStock(

            InventoryItem inventoryItem,

            boolean inventoryTrackingEnabled,

            boolean active

    ) {

        if (!inventoryTrackingEnabled || !active) {
            return false;
        }

        return inventoryItem.getCurrentQuantity()

                .compareTo(
                        inventoryItem.getMinimumStockLevel()
                ) <= 0;
    }

    // Check whether an operational item has no stock

    public boolean isOutOfStock(

            InventoryItem inventoryItem,

            boolean inventoryTrackingEnabled,

            boolean active

    ) {

        if (!inventoryTrackingEnabled || !active) {
            return false;
        }

        return inventoryItem.getCurrentQuantity()

                .compareTo(BigDecimal.ZERO) == 0;
    }

    // Convert a page of inventory entities into response DTOs

    public InventoryPageResponse<InventoryItemResponse>
    toPageResponse(

            Page<InventoryItem> inventoryPage,

            Function<InventoryItem, InventoryItemResponse>
                    responseMapper

    ) {

        Objects.requireNonNull(
                inventoryPage,
                "Inventory page cannot be null"
        );

        Objects.requireNonNull(
                responseMapper,
                "Response mapper cannot be null"
        );

        Page<InventoryItemResponse> responsePage =
                inventoryPage.map(responseMapper);

        return InventoryPageResponse.from(responsePage);
    }
}
