package com.dukanKhataBackend.demo.modules.operations;

import java.math.BigDecimal;
import java.util.Map;
import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.*;

final class IngredientCosting {
    enum Method { AVERAGE, MANUAL, ZERO, UNKNOWN }
    record Price(Method method, BigDecimal rate) {
        Long amount(BigDecimal quantity) {
            if (rate == null) return null;
            BigDecimal amount = quantity.multiply(rate);
            require(amount.compareTo(new BigDecimal("92233720368547758.07")) <= 0, "Ingredient cost too large");
            return paise(amount);
        }
    }

    static Price resolve(Map<String,Object> row, BigDecimal average) {
        boolean tracked = booleanValue(row,"inventory_tracking_enabled");
        String value = textValue(row,"costing_method");
        Method method = value == null ? (tracked ? Method.AVERAGE : Method.UNKNOWN) : Method.valueOf(value);
        return switch (method) {
            case MANUAL -> new Price(method, decimalValue(row,"manual_unit_cost").movePointLeft(
                "PIECE".equals(textValue(row,"base_unit")) ? 0 : 3));
            case ZERO -> new Price(method, BigDecimal.ZERO);
            case AVERAGE -> tracked && average != null ? new Price(method,average) : new Price(Method.UNKNOWN,null);
            case UNKNOWN -> new Price(method,null);
        };
    }
}
