package com.dukanKhataBackend.demo.modules.inventory.enums;

public enum StockMovementType {

    OPENING_STOCK(true),

    PURCHASE(true),

    PRODUCTION_CONSUMPTION(false),

    PRODUCT_SALE(false),

    WASTAGE(false),

    DAMAGE(false),

    ADJUSTMENT_IN(true),

    ADJUSTMENT_OUT(false),

    RETURN_IN(true),

    RETURN_OUT(false);

    private final boolean stockIn;

    StockMovementType(boolean stockIn) {

        this.stockIn = stockIn;
    }

    public boolean isStockIn() {

        return stockIn;
    }

    public boolean isStockOut() {

        return !stockIn;
    }
}
