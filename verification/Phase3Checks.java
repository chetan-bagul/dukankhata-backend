package com.dukanKhataBackend.demo.modules.operations;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.modules.inventory.calculation.*;
import static com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit.*;
import java.math.BigDecimal;
import static java.math.BigDecimal.*;
import java.util.*;

public class Phase3Checks {
    static int count;
    static void eq(Object expected, Object actual) {
        count++;
        if (expected instanceof BigDecimal a && actual instanceof BigDecimal b && a.compareTo(b)==0) return;
        if (!Objects.equals(expected,actual)) throw new AssertionError(expected+" vs "+actual);
    }
    static void rejects(Runnable r) {
        count++;
        try { r.run(); throw new AssertionError("Expected rejection"); }
        catch (BusinessException expected) { }
    }
    public static void main(String[] args) {
        var engine = new StockCalculationEngine(new InventoryQuantityCalculator(), new InventoryCostCalculator());
        var three=engine.calculateStockIn(ZERO,ZERO,valueOf(3),TEN,PIECE);
        var sale=engine.calculateStockOut(three.quantityAfter(),three.averageUnitCostAfter(),ONE,PIECE);
        var restock=engine.calculateStockIn(sale.quantityAfter(),sale.averageUnitCostAfter(),ONE,ONE,PIECE);
        eq(valueOf(767,2),restock.inventoryValueAfter());
        eq(ONE,restock.movementValue());
        var finish=engine.calculateStockOut(restock.quantityAfter(),restock.averageUnitCostAfter(),valueOf(3),PIECE);
        eq(valueOf(11),finish.movementValue().add(sale.movementValue()));
        eq(ZERO,finish.inventoryValueAfter());
        rejects(()->engine.calculateStockIn(ZERO,ZERO,valueOf(3000000),valueOf(1,2),GRAM));
        eq(10000L,FinancialMath.revenue(1000,10));
        rejects(()->FinancialMath.revenue(Long.MAX_VALUE,2));
        rejects(()->FinancialMath.revenue(1000,-1));
        var r = new HashMap<String,Object>();
        for (String k:"estimate operating unclassified loss".split(" ")) r.put(k,ZERO);
        r.put("sales",10000L); r.put("cogs",6250L); r.put("purchases",12500L); r.put("paid",5000L);
        FinancialMath.calculate(r);
        eq(valueOf(3750),r.get("profit"));
        eq(valueOf(3750,2),r.get("margin"));
        r.put("loss",50L); r.put("operating",1000L);
        FinancialMath.calculate(r);
        eq(valueOf(2700),r.get("profit"));
        eq(valueOf(5400),FinancialMath.total(List.of(r,r)).get("profit"));
        r.put("unclassified",1L);
        FinancialMath.calculate(r); eq(null,r.get("profit"));
        r.put("unclassified",ZERO); r.put("cogs",null);
        FinancialMath.calculate(r); eq(null,r.get("gross")); eq(null,r.get("profit"));
        eq(null,FinancialMath.total(List.of(r)).get("profit"));
        r.put("cogs",ZERO); r.put("sales",ZERO);
        FinancialMath.calculate(r); eq(null,r.get("margin")); eq(valueOf(-1050),r.get("profit"));
        eq(ZERO,FinancialMath.total(List.of()).get("profit"));
        System.out.println("PASS: "+count+" receipt and financial checks");
    }
}
