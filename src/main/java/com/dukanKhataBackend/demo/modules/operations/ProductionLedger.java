package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.LedgerRequests.*;
import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.*;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import com.dukanKhataBackend.demo.modules.inventory.calculation.StockIssuePreview;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.time.LocalDate;
import java.util.*;

/** Previews recipe yield and cost, records production, and manages stock consumption. */
@Service
public class ProductionLedger {
    private final LedgerSupport support;
    private final LedgerStore db;

    public ProductionLedger(LedgerSupport support) {
        this.support = support;
        this.db = support.db;
    }

    record Consumption(
            long ingredientId,
            String name,
            String unit,
            BigDecimal quantity,
            boolean tracked,
            Map<String, Object> inventory,
            BigDecimal averageCost,
            Long cost,
            boolean sufficient, IngredientCosting.Price price, Long stockCost) {}

    record Plan(
            Map<String, Object> recipe,
            Map<String, Object> product,
            long estimated,
            long price,
            long revenue,
            long known,
            Long total,
            BigDecimal costPerServing,
            Long estimatedProfit,
            boolean sufficient,
            List<Consumption> lines) {}

    Plan calculate(long businessId, Production request) {
        return calculate(businessId, request, new StockIssuePreview(support.stock));
    }

    Plan calculate(long businessId, Production request, StockIssuePreview issues) {
        var product =
                db.one(
                        "SELECT * FROM dukan_khata.products WHERE business_id=? AND id=? AND active AND tracking_type='BATCH_BASED'",
                        businessId,
                        request.productId());
        var recipe =
                db.one(
                        "SELECT * FROM dukan_khata.product_recipes WHERE business_id=? AND product_id=? AND active",
                        businessId,
                        request.productId());
        if (request.expectedRecipeVersion() != null) {
            require(
                    longValue(recipe, "version") == request.expectedRecipeVersion(),
                    "Recipe changed. Preview again.");
        }
        BigDecimal yield =
                "COMBINED_VOLUME".equals(textValue(recipe, "batch_calculation_mode"))
                        ? decimalValue(recipe, "usable_output_volume_ml")
                                .multiply(request.batchCount())
                                .divideToIntegralValue(decimalValue(recipe, "serving_size_ml"))
                        : request.batchCount()
                                .multiply(
                                        BigDecimal.valueOf(
                                                longValue(recipe, "servings_per_batch")));
        long estimated = yield.setScale(0, RoundingMode.DOWN).longValueExact();
        require(estimated > 0 && estimated <= 1000000000L, "Invalid serving count");
        long servings = request.actualServings() == null ? estimated : request.actualServings();
        require(servings <= 1000000000L, "Actual servings too large");
        long price = paise(decimalValue(product, "selling_price")),
                revenue = FinancialMath.revenue(price, servings);
        long known = 0;
        boolean missingCosts = false, sufficient = true;
        List<Consumption> lines = new ArrayList<>();
        var ingredients =
                db.rows(
                        """
            SELECT ri.ingredient_id,ri.base_unit,min(ri.ingredient_name_snapshot) AS ingredient_name,
                sum(ri.normalized_quantity) AS quantity,i.inventory_tracking_enabled,i.costing_method,i.manual_unit_cost,
                v.id,v.version,v.current_quantity,v.average_unit_cost
            FROM dukan_khata.recipe_ingredients ri JOIN dukan_khata.ingredients i
              ON i.business_id=ri.business_id AND i.id=ri.ingredient_id
            LEFT JOIN dukan_khata.inventory_items v ON v.business_id=ri.business_id
              AND v.ingredient_id=ri.ingredient_id AND v.base_unit=ri.base_unit
            WHERE ri.business_id=? AND ri.recipe_id=?
            GROUP BY ri.ingredient_id,ri.base_unit,i.inventory_tracking_enabled,i.costing_method,i.manual_unit_cost,
                     v.id,v.version,v.current_quantity,v.average_unit_cost ORDER BY ri.ingredient_id
            """,
                        businessId,
                        longValue(recipe, "id"));
        require(!ingredients.isEmpty(), "Recipe has no ingredients");
        for (var row : ingredients) {
            long ingredient = longValue(row, "ingredient_id");
            String unit = textValue(row, "base_unit");
            BigDecimal quantity = decimalValue(row, "quantity").multiply(request.batchCount());
            try {
                quantity =
                        quantity.setScale(unit.equals("PIECE") ? 0 : 3, RoundingMode.UNNECESSARY);
            } catch (ArithmeticException e) {
                throw invalid("Recipe quantity is not exact. Adjust batch count.");
            }
            require(
                    quantity.signum() > 0 && quantity.precision() - quantity.scale() <= 15,
                    "Invalid ingredient quantity");
            boolean tracked = booleanValue(row, "inventory_tracking_enabled");
            Map<String, Object> inventory = tracked && row.get("id") != null ? row : null;
            boolean enough =
                    !tracked
                            || (inventory != null
                                    && decimalValue(inventory, "current_quantity")
                                                    .compareTo(quantity)
                                            >= 0);
            BigDecimal averageCost =
                    inventory == null ? null : decimalValue(inventory, "average_unit_cost");
            // Inventory always uses the stock engine's rounded amount, even for manual recipes.
            Long stockCost = averageCost == null ? null : issuePaise(issues, inventory, quantity);
            var resolved = IngredientCosting.resolve(row, averageCost);
            Long cost = resolved.method() == IngredientCosting.Method.AVERAGE
                    ? stockCost : resolved.amount(quantity);
            if (cost != null) {
                known = DayEntryLedger.add(known, cost);
            } else {
                missingCosts = true;
            }
            sufficient &= enough;
            lines.add(
                    new Consumption(
                            ingredient,
                            textValue(row, "ingredient_name"),
                            unit,
                            quantity,
                            tracked,
                            inventory,
                            averageCost,
                            cost,
                            enough, resolved, stockCost));
        }
        Long total = missingCosts ? null : known;
        BigDecimal costPerServing =
                total == null || servings == 0
                        ? null
                        : rupees(total)
                                .divide(BigDecimal.valueOf(servings), 8, RoundingMode.HALF_UP);
        return new Plan(
                recipe,
                product,
                estimated,
                price,
                revenue,
                known,
                total,
                costPerServing,
                total == null ? null : revenue - total,
                sufficient,
                lines);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String, Object> preview(long businessId, Production request) {
        support.access.requireActiveBusiness(businessId);
        var plan = calculate(businessId, request);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("recipe_version", longValue(plan.recipe(), "version"));
        response.put("batch_unit", textValue(plan.recipe(), "batch_unit"));
        response.put("estimated_servings", plan.estimated());
        response.put("estimated_revenue_paise", plan.revenue());
        response.put("known_cost_paise", plan.known());
        response.put("total_cost_paise", plan.total());
        response.put("cost_per_serving", plan.costPerServing());
        response.put("estimated_profit_paise", plan.estimatedProfit());
        response.put("sufficient_stock", plan.sufficient());
        response.put(
                "ingredients",
                plan.lines().stream()
                        .map(
                                line -> {
                                    Map<String, Object> row = new LinkedHashMap<>();
                                    row.put("ingredient_id", line.ingredientId());
                                    row.put("name", line.name());
                                    row.put("base_unit", line.unit());
                                    row.put("required_quantity", line.quantity());
                                    row.put("tracked", line.tracked());
                                    row.put(
                                            "available_quantity",
                                            line.inventory() == null
                                                    ? null
                                                    : decimalValue(
                                                            line.inventory(), "current_quantity"));
                                    row.put("cost_paise", line.cost());
                                    row.put("costing_method", line.price().method().name());
                                    row.put("sufficient", line.sufficient());
                                    return row;
                                })
                        .toList());
        return response;
    }

    Map<String, Object> load(long businessId, long id) {
        var batch =
                db.one(
                        "SELECT p.*,l.day_entry_id FROM dukan_khata.production_batches p LEFT JOIN dukan_khata.day_entry_production l ON l.business_id=p.business_id AND l.production_batch_id=p.id WHERE p.business_id=? AND p.id=?",
                        businessId,
                        id);
        var lines = db.rows(
                        "SELECT * FROM dukan_khata.production_batch_ingredients WHERE business_id=? AND batch_id=? ORDER BY id",
                        businessId,
                        id);
        for (var line : lines) {
            line.put("stock_cost_paise", line.get("consumption_cost_paise"));
            if (line.get("costing_method") != null) {
                line.put("consumption_cost_paise", line.get("recipe_cost_paise"));
            }
        }
        batch.put("ingredients", lines);
        return batch;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(long businessId, long id) {
        support.requireOwnedBusiness(businessId);
        return load(businessId, id);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> list(
            long businessId, LocalDate from, LocalDate to, int page, int size) {
        support.requireOwnedBusiness(businessId);
        return support.page(
                "SELECT * FROM dukan_khata.production_batches WHERE business_id=? AND production_date BETWEEN ? AND ? ORDER BY production_date DESC,id DESC",
                List.of(
                        businessId,
                        from == null ? LocalDate.of(1900, 1, 1) : from,
                        to == null ? LocalDate.of(9999, 12, 31) : to),
                page,
                size);
    }

    @Transactional
    public Map<String, Object> create(long businessId, Production request) {
        support.lockActiveBusiness(businessId);
        Long replay =
                support.findRecordedRequest(businessId, "PRODUCTION", request.requestId(), request);
        if (replay != null) {
            return load(businessId, replay);
        }
        var plan = calculate(businessId, request);
        require(plan.sufficient(), "Insufficient tracked ingredient stock. No stock deducted.");
        long id =
                db.insert(
                        """
            INSERT INTO dukan_khata.production_batches(business_id,product_id,recipe_id,recipe_version,product_name,batch_unit,production_date,batch_count,servings_per_batch,estimated_servings,actual_servings,selling_price_paise,estimated_revenue_paise,known_cost_paise,total_cost_paise,cost_per_serving,estimated_profit_paise,notes,request_id,created_by)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,
                        businessId,
                        request.productId(),
                        longValue(plan.recipe(), "id"),
                        longValue(plan.recipe(), "version"),
                        textValue(plan.product(), "name"),
                        textValue(plan.recipe(), "batch_unit"),
                        request.productionDate(),
                        request.batchCount(),
                        longValue(plan.recipe(), "servings_per_batch"),
                        plan.estimated(),
                        request.actualServings(),
                        plan.price(),
                        plan.revenue(),
                        plan.known(),
                        plan.total(),
                        plan.costPerServing(),
                        plan.estimatedProfit(),
                        request.notes(),
                        request.requestId(),
                        support.currentUserId());
        for (var line : plan.lines()) {
            Long inventory = null, movement = null;
            if (line.tracked()) {
                inventory = longValue(line.inventory(), "id");
                var result =
                        support.stock.calculateStockOut(
                                decimalValue(line.inventory(), "current_quantity"),
                                line.averageCost(),
                                line.quantity(),
                                BaseUnit.valueOf(line.unit()));
                require(line.stockCost() != null && paise(result.movementValue()) == line.stockCost(),
                        "Ingredient cost changed. Preview again.");
                movement =
                        support.movement(
                                businessId,
                                line.inventory(),
                                "PRODUCTION_CONSUMPTION",
                                "PRODUCTION",
                                id,
                                result,
                                "Production batch #" + id);
            }
            db.insert(
                    "INSERT INTO dukan_khata.production_batch_ingredients(business_id,batch_id,ingredient_id,ingredient_name,base_unit,consumed_quantity,tracked,unit_cost_snapshot,consumption_cost_paise,inventory_item_id,stock_movement_id,costing_method,recipe_rate_snapshot,recipe_cost_paise) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    businessId,
                    id,
                    line.ingredientId(),
                    line.name(),
                    line.unit(),
                    line.quantity(),
                    line.tracked(),
                    line.averageCost(),
                    line.stockCost(),
                    inventory,
                    movement,
                    line.price().method().name(),
                    line.price().rate(),
                    line.cost());
        }
        support.recordCompletedRequest(businessId, "PRODUCTION", request.requestId(), request, id);
        support.cache.evictInventoryCaches(businessId);
        return load(businessId, id);
    }

    @Transactional
    public Map<String, Object> cancel(long businessId, long id, Reason reason) {
        support.lockActiveBusiness(businessId);
        var batch = load(businessId, id);
        if ("CANCELLED".equals(textValue(batch, "status"))) {
            return batch;
        }
        require(
                db.number(
                                "SELECT count(*) FROM dukan_khata.day_entry_production WHERE business_id=? AND production_batch_id=?",
                                businessId,
                                id)
                        == 0,
                "Cancel the linked day entry instead");
        for (var line :
                db.rows(
                        "SELECT * FROM dukan_khata.production_batch_ingredients WHERE business_id=? AND batch_id=? AND tracked ORDER BY id",
                        businessId,
                        id)) {
            support.reverse(
                    businessId,
                    line,
                    "RETURN_IN",
                    "PRODUCTION_REVERSAL",
                    id,
                    decimalValue(line, "unit_cost_snapshot"),
                    reason.reason());
        }
        db.write(
                "UPDATE dukan_khata.production_batches SET status='CANCELLED',cancelled_at=now(),cancellation_reason=? WHERE business_id=? AND id=?",
                reason.reason(),
                businessId,
                id);
        support.cache.evictInventoryCaches(businessId);
        return load(businessId, id);
    }
}
