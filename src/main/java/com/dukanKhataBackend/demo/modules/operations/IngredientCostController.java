package com.dukanKhataBackend.demo.modules.operations;

import com.dukanKhataBackend.demo.common.response.ApiResponse;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.*;
import static com.dukanKhataBackend.demo.modules.operations.IngredientCosting.Method;

@RestController
@RequestMapping("/api/v1/businesses/{businessId}/ingredient-costs/{id}")
public class IngredientCostController {
    private final LedgerSupport h;
    public IngredientCostController(LedgerSupport support) { this.h = support; }

    public record Change(Method method, BigDecimal manualUnitCost, Long revision) {}

    private Map<String,Object> current(long businessId, long id) {
        var row = h.db.one("""
            SELECT i.id,i.base_unit,i.active,i.inventory_tracking_enabled,i.costing_method,
                   i.manual_unit_cost,i.costing_revision,v.average_unit_cost
              FROM dukan_khata.ingredients i LEFT JOIN dukan_khata.inventory_items v
                ON v.business_id=i.business_id AND v.ingredient_id=i.id AND v.base_unit=i.base_unit
             WHERE i.business_id=? AND i.id=?
            """,businessId,id);
        var price = IngredientCosting.resolve(row,decimalValue(row,"average_unit_cost"));
        row.put("method",price.method().name());
        row.put("rate_per_base_unit",price.rate());
        return row;
    }

    @GetMapping
    @Transactional(readOnly=true)
    public ApiResponse<Object> get(@PathVariable long businessId, @PathVariable long id) {
        h.requireOwnedBusiness(businessId);
        return ApiResponse.success("Success",LedgerStore.view(current(businessId,id)));
    }

    @PutMapping
    @Transactional
    public ApiResponse<Object> save(@PathVariable long businessId, @PathVariable long id,
                                    @RequestBody Change change) {
        h.lockActiveBusiness(businessId);
        var row = current(businessId,id);
        require(booleanValue(row,"active"),"Ingredient is inactive");
        require(change.method()!=null && change.revision()!=null,"Invalid costing method");
        require(longValue(row,"costing_revision")==change.revision(),"Cost changed. Reopen the ingredient.");
        if (change.method()==Method.AVERAGE)
            require(booleanValue(row,"inventory_tracking_enabled"),"Enable stock tracking first.");
        var price = change.manualUnitCost();
        if (change.method()==Method.MANUAL)
            require(price!=null && price.signum()>0 && price.scale()<=2 &&
                    price.compareTo(new BigDecimal("9999999999.99"))<=0,"Invalid manual price");
        else require(price==null,"Invalid manual price");
        h.db.write("""
            UPDATE dukan_khata.ingredients SET costing_method=?, manual_unit_cost=?,
                   costing_revision=costing_revision+1, updated_at=CURRENT_TIMESTAMP
            WHERE business_id=? AND id=?
            """,change.method().name(),price,businessId,id);
        return ApiResponse.success("Success",LedgerStore.view(current(businessId,id)));
    }
}
