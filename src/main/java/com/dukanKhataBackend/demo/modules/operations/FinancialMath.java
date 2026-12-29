package com.dukanKhataBackend.demo.modules.operations;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import java.math.*;
import java.util.*;

/** Integer paise at ledger boundaries. Missing cost must stay unknown. */
final class FinancialMath {
    private FinancialMath() {}

    static long revenue(long price, long units) {
        if (price < 0 || units < 0 || (units != 0 && price > 99999999999999L / units)) {
            throw new BusinessException("Sales amount out of range");
        }
        return price * units;
    }

    private static BigDecimal amount(Map<String, Object> row, String field) {
        Object value = row.get(field);
        if (value == null) return null;
        if (value instanceof BigDecimal decimal) return decimal;
        return new BigDecimal(value.toString());
    }

    private static final String[] AMOUNTS =
            ("sales estimate cash upi bank given recovery advances "
                            + "pending_credit collections cash_flow operating purchases paid loss unclassified refunds discounts cogs")
                    .split(" ");

    static void calculate(Map<String, Object> row) {
        BigDecimal sales = amount(row, "sales");
        BigDecimal cost = amount(row, "cogs");
        BigDecimal gross = cost == null ? null : sales.subtract(cost);
        BigDecimal profit =
                gross == null || amount(row, "unclassified").signum() != 0
                        ? null
                        : gross.subtract(amount(row, "operating"))
                                .subtract(amount(row, "loss"));
        row.put("gross", gross);
        row.put("profit", profit);
        row.put(
                "margin",
                profit == null || sales.signum() == 0
                        ? null
                        : profit.movePointRight(2).divide(sales, 2, RoundingMode.HALF_UP));
        row.put("difference", sales.subtract(amount(row, "estimate")));
    }

    static Map<String, Object> total(List<Map<String, Object>> days) {
        var result = new LinkedHashMap<String, Object>();
        for (String key : AMOUNTS) {
            BigDecimal amount = BigDecimal.ZERO;
            for (var day : days) {
                if (day.get(key) == null) {
                    amount = null;
                    break;
                }
                amount = amount.add(amount(day, key));
            }
            result.put(key, amount);
        }
        calculate(result);
        return result;
    }
}
