package com.dukanKhataBackend.demo.modules.operations;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;

class FinancialMathTest {
    @Test void noDoubleCountingPurchaseOrSettlement() {
        Map<String,Object> day = new HashMap<>();
        day.put("sales",10000L);
        day.put("estimate",10000L);
        day.put("cogs",6250L);
        day.put("operating",500L);
        day.put("loss",100L);
        day.put("purchases",12500L);
        day.put("paid",12500L);
        day.put("unclassified",0L);
        FinancialMath.calculate(day);
        assertEquals(new BigDecimal("3150"),day.get("profit"));
        assertEquals(new BigDecimal("31.50"),day.get("margin"));
        day.put("unclassified",1L);
        FinancialMath.calculate(day);
        assertNull(day.get("profit"));
        day.put("cogs",null);
        assertNull(FinancialMath.total(List.of(day)).get("gross"));
    }

    @Test void revenueBoundsAreCheckedBeforeMultiplication() {
        assertEquals(10000L,FinancialMath.revenue(1000,10));
        assertThrows(BusinessException.class,()->FinancialMath.revenue(Long.MAX_VALUE,2));
    }
}
