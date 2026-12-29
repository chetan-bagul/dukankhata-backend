package com.dukanKhataBackend.demo.modules.inventory.cache;

import java.time.Duration;

public final class InventoryCacheNames {

    // Inventory item details cache.

    public static final String INVENTORY_ITEM =
            "inventory-item";

    // Inventory dashboard summary cache.

    public static final String INVENTORY_SUMMARY =
            "inventory-summary";

    // Paginated inventory list cache.

    public static final String INVENTORY_LIST =
            "inventory-list";

    // Low-stock inventory cache.

    public static final String INVENTORY_LOW_STOCK =
            "inventory-low-stock";

    // Cache expiration configuration.

    public static final Duration ITEM_TTL =
            Duration.ofSeconds(60);

    public static final Duration SUMMARY_TTL =
            Duration.ofSeconds(60);

    public static final Duration LIST_TTL =
            Duration.ofSeconds(30);

    public static final Duration LOW_STOCK_TTL =
            Duration.ofSeconds(30);

    // Prevent object creation.

    private InventoryCacheNames() {
    }
}
