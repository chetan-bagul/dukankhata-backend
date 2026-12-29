package com.dukanKhataBackend.demo.modules.inventory.cache;

import com.dukanKhataBackend.demo.modules.inventory.dto.request.InventoryFilterRequest;

import java.util.Objects;

public final class InventoryCacheKey {

    private InventoryCacheKey() {
    }

    // Business-specific key.

    public static String business(Long businessId) {

        Objects.requireNonNull(
                businessId,
                "Business ID is required"
        );

        return "business:" + businessId;
    }

    // Individual inventory item key.

    public static String item(
            Long businessId,
            Long inventoryItemId
    ) {

        Objects.requireNonNull(
                inventoryItemId,
                "Inventory item ID is required"
        );

        return business(businessId)
                + ":item:"
                + inventoryItemId;
    }

    // Inventory summary key.

    public static String summary(Long businessId) {

        return business(businessId);
    }

    // Paginated inventory list key.

    public static String list(
            Long businessId,
            InventoryFilterRequest filter
    ) {

        Objects.requireNonNull(
                filter,
                "Inventory filter is required"
        );

        return business(businessId)

                + ":type:"
                + filter.itemType()

                + ":lowStock:"
                + filter.lowStockOnly()

                + ":outOfStock:"
                + filter.outOfStockOnly()

                + ":page:"
                + filter.page()

                + ":size:"
                + filter.size()

                + ":sort:"
                + filter.sortBy()

                + ":direction:"
                + filter.sortDirection();
    }
}
