package com.dukanKhataBackend.demo.modules.operations;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IngredientCostingTest {
    private final Map<String,Object> row = new HashMap<>();
    private Long price(String method, String unit, String amount) {
        row.put("base_unit",unit);
        row.put("costing_method",method);
        row.put("manual_unit_cost",new BigDecimal("2.00"));
        return IngredientCosting.resolve(row, new BigDecimal("0.05")).amount(new BigDecimal(amount));
    }

    @Test void manualLiquid() { assertEquals(150L,price("MANUAL","ML","750")); }
    @Test void manualWeight() { assertEquals(50L,price("MANUAL","GRAM","250")); }
    @Test void perPiece() { assertEquals(600L,price("MANUAL","PIECE","3")); }
    @Test void freeAndUnknownDiffer() {
        assertEquals(0L,price("ZERO","ML","750"));
        assertNull(price("UNKNOWN","ML","750"));
        assertNull(price(null,"ML","750"));
    }
    @Test void legacyAverageAndPause() {
        row.put("inventory_tracking_enabled",true);
        assertEquals(3750L,price(null,"ML","750"));
        assertNull(IngredientCosting.resolve(row,null).amount(BigDecimal.ONE));
        row.put("inventory_tracking_enabled",false);
        assertNull(price("AVERAGE","ML","750"));
    }
    @Test void trackedOverridesAndRounding() {
        row.put("inventory_tracking_enabled",true);
        assertEquals(1L,price("MANUAL","ML","2.5"));
        assertEquals(0L,price("ZERO","ML","750"));
        assertNull(price("UNKNOWN","ML","750"));
    }
}
