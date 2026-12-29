package com.dukanKhataBackend.demo.modules.operations;

import com.dukanKhataBackend.demo.common.exception.*;
import com.dukanKhataBackend.demo.common.util.CurrentUserUtil;
import com.dukanKhataBackend.demo.modules.inventory.cache.InventoryCacheService;
import com.dukanKhataBackend.demo.modules.inventory.calculation.*;
import com.dukanKhataBackend.demo.modules.recipe.security.RecipeBusinessAccess;

import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

import java.math.*;
import java.security.MessageDigest;
import java.util.*;

/** Provides business access checks, request replay, and stock movement writes for the ledgers. */
@Component
public class LedgerSupport {
    final LedgerStore db;
    final RecipeBusinessAccess access;
    final CurrentUserUtil user;
    final StockCalculationEngine stock;
    final InventoryCacheService cache;
    final ObjectMapper json;

    public LedgerSupport(
            LedgerStore db,
            RecipeBusinessAccess access,
            CurrentUserUtil user,
            StockCalculationEngine stock,
            InventoryCacheService cache,
            ObjectMapper json) {
        this.db = db;
        this.access = access;
        this.user = user;
        this.stock = stock;
        this.cache = cache;
        this.json = json;
    }

    static BusinessException invalid(String message) {
        return new BusinessException(message);
    }

    static void require(boolean condition, String message) {
        if (!condition) {
            throw invalid(message);
        }
    }

    static long longValue(Map<String, Object> row, String column) {
        return ((Number) row.get(column)).longValue();
    }

    static BigDecimal decimalValue(Map<String, Object> row, String column) {
        return (BigDecimal) row.get(column);
    }

    static boolean booleanValue(Map<String, Object> row, String column) {
        return Boolean.TRUE.equals(row.get(column));
    }

    static String textValue(Map<String, Object> row, String column) {
        return Objects.toString(row.get(column), null);
    }

    static BigDecimal rupees(long paise) {
        return BigDecimal.valueOf(paise, 2);
    }

    static long paise(BigDecimal rupees) {
        try {
            return rupees.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
        } catch (ArithmeticException outOfRange) {
            throw invalid("Amount out of range");
        }
    }

    static long issuePaise(StockIssuePreview preview, Map<String, Object> row, BigDecimal quantity) {
        return paise(preview.issue(longValue(row, "id"), decimalValue(row, "current_quantity"),
                decimalValue(row, "average_unit_cost"), quantity,
                com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit.valueOf(textValue(row, "base_unit"))));
    }

    static BigDecimal originalMovementValue(Map<String, Object> row) {
        BigDecimal stored = decimalValue(row, "movement_amount");
        if (stored != null) return stored;
        return decimalValue(row, "quantity").abs().multiply(decimalValue(row, "unit_cost"))
                .setScale(2, RoundingMode.HALF_UP);
    }

    static long money(long amount) {
        require(amount > 0 && amount <= 99999999999999L, "Amount out of range");
        return amount;
    }

    void requireOwnedBusiness(long businessId) {
        access.requireOwnedBusiness(businessId);
    }

    void lockActiveBusiness(long businessId) {
        access.lockActiveBusiness(businessId);
    }

    long currentUserId() {
        return user.getCurrentUserId();
    }

    private String hash(Object payload) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(json.writeValueAsBytes(payload)));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot hash request", e);
        }
    }

    Long findRecordedRequest(long businessId, String operation, UUID requestId, Object payload) {
        var rows =
                db.rows(
                        "SELECT * FROM dukan_khata.operation_requests WHERE business_id=? AND operation=? AND request_id=?",
                        businessId,
                        operation,
                        requestId);
        if (rows.isEmpty()) {
            return null;
        }
        var recordedRequest = rows.getFirst();
        if (!hash(payload).equals(textValue(recordedRequest, "payload_hash"))) {
            throw new DuplicateResourceException("Request ID already used with different data");
        }
        return longValue(recordedRequest, "resource_id");
    }

    void recordCompletedRequest(
            long businessId, String operation, UUID requestId, Object payload, long id) {
        db.write(
                "INSERT INTO dukan_khata.operation_requests(business_id,operation,request_id,payload_hash,resource_id) VALUES (?,?,?,?,?)",
                businessId,
                operation,
                requestId,
                hash(payload),
                id);
    }

    Map<String, Object> page(String query, List<Object> args, int page, int size) {
        require(page >= 0 && page <= 100000 && size > 0 && size <= 100, "Invalid pagination");
        long total = db.number("SELECT count(*) FROM (" + query + ") q", args.toArray());
        var pageArguments = new ArrayList<>(args);
        pageArguments.add(size);
        pageArguments.add((long) page * size);
        return Map.of(
                "content",
                db.rows(query + " LIMIT ? OFFSET ?", pageArguments.toArray()),
                "totalElements",
                total,
                "page",
                page,
                "size",
                size);
    }

    Map<String, Object> inventory(
            long businessId, String type, long item, String unit, boolean create) {
        String column = type.equals("INGREDIENT") ? "ingredient_id" : "product_id";
        String sql =
                "SELECT * FROM dukan_khata.inventory_items WHERE business_id=? AND "
                        + column
                        + "=?";
        var rows = db.rows(sql, businessId, item);
        if (rows.isEmpty() && create) {
            db.write(
                    "INSERT INTO dukan_khata.inventory_items(business_id,item_type,"
                            + column
                            + ",base_unit) VALUES (?,?,?,?)",
                    businessId,
                    type,
                    item,
                    unit);
            return db.one(sql, businessId, item);
        }
        return rows.isEmpty() ? null : rows.getFirst();
    }

    long movement(
            long businessId,
            Map<String, Object> inventory,
            String type,
            String referenceType,
            long referenceId,
            StockCalculationResult result,
            String reason) {
        return movement(
                businessId,
                inventory,
                type,
                referenceType,
                referenceId,
                result.quantityBefore(),
                result.movementQuantity(),
                result.quantityAfter(),
                result.movementUnitCost(),
                result.averageUnitCostAfter(),
                result.movementValue(),
                reason);
    }

    long movement(
            long businessId,
            Map<String, Object> inventoryRow,
            String type,
            String referenceType,
            long referenceId,
            BigDecimal before,
            BigDecimal delta,
            BigDecimal after,
            BigDecimal unitCost,
            BigDecimal averageCostAfter,
            BigDecimal movementAmount,
            String reason) {
        long id = longValue(inventoryRow, "id");
        int changed = db.updateCount("""
                UPDATE dukan_khata.inventory_items
                SET current_quantity=?,average_unit_cost=?,version=version+1,updated_at=now()
                WHERE business_id=? AND id=? AND version=? AND current_quantity=?
                """, after, averageCostAfter, businessId, id, longValue(inventoryRow, "version"), before);
        if (changed != 1) {
            throw new DuplicateResourceException("Stock changed. Refresh the preview before saving.");
        }
        return db.insert(
                "INSERT INTO dukan_khata.stock_movements(business_id,inventory_item_id,movement_type,base_unit,quantity,quantity_before,quantity_after,unit_cost,reference_type,reference_id,reason,movement_amount) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                businessId,
                id,
                type,
                textValue(inventoryRow, "base_unit"),
                delta,
                before,
                after,
                unitCost,
                referenceType,
                referenceId,
                reason,
                movementAmount);
    }

    void reverse(
            long businessId,
            Map<String, Object> line,
            String type,
            String referenceType,
            long referenceId,
            BigDecimal originalAverage,
            String reason) {
        long id = longValue(line, "inventory_item_id"),
                movementId = longValue(line, "stock_movement_id");
        var inventoryRow =
                db.one(
                        "SELECT * FROM dukan_khata.inventory_items WHERE business_id=? AND id=?",
                        businessId,
                        id);
        var latest =
                db.one(
                        "SELECT * FROM dukan_khata.stock_movements WHERE business_id=? AND inventory_item_id=? ORDER BY id DESC LIMIT 1",
                        businessId,
                        id);
        require(
                longValue(latest, "id") == movementId,
                "Cannot reverse after later stock movements");
        var quantity = decimalValue(inventoryRow, "current_quantity");
        require(
                quantity.compareTo(decimalValue(latest, "quantity_after")) == 0,
                "Stock changed; reversal not safe");
        var delta = decimalValue(latest, "quantity").negate();
        require(quantity.add(delta).signum() >= 0, "Reversal would make stock negative");
        movement(
                businessId,
                inventoryRow,
                type,
                referenceType,
                referenceId,
                quantity,
                delta,
                quantity.add(delta),
                decimalValue(latest, "unit_cost"),
                originalAverage,
                originalMovementValue(latest),
                reason);
    }
}
