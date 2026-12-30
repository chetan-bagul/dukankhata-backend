package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.LedgerRequests.*;
import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.*;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import com.dukanKhataBackend.demo.modules.inventory.calculation.StockCalculationResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.time.LocalDate;
import java.util.*;

/** Posts supplier invoices, increases tracked stock, and creates the linked expense. */
@Service
public class PurchaseLedger {
    private final LedgerSupport support;
    private final LedgerStore db;
    private final ExpenseLedger expenses;

    public PurchaseLedger(LedgerSupport support, ExpenseLedger expenses) {
        this.support = support;
        this.db = support.db;
        this.expenses = expenses;
    }

    Map<String, Object> load(long businessId, long id) {
        var purchase =
                db.one(
                        "SELECT * FROM dukan_khata.purchases WHERE business_id=? AND id=?",
                        businessId,
                        id);
        purchase.put(
                "items",
                db.rows(
                        "SELECT * FROM dukan_khata.purchase_items WHERE business_id=? AND purchase_id=? ORDER BY id",
                        businessId,
                        id));
        long expense =
                db.number(
                        "SELECT id FROM dukan_khata.expenses WHERE business_id=? AND purchase_id=?",
                        businessId,
                        id);
        purchase.put("expense", expenses.load(businessId, expense));
        return purchase;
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
                """
            SELECT p.*,e.id AS expense_id,COALESCE(pay.paid,0) AS paid_paise
            FROM dukan_khata.purchases p JOIN dukan_khata.expenses e ON e.business_id=p.business_id AND e.purchase_id=p.id
            LEFT JOIN LATERAL (SELECT sum(amount_paise)::bigint AS paid FROM dukan_khata.expense_payments
              WHERE business_id=p.business_id AND expense_id=e.id AND status='POSTED') pay ON true
            WHERE p.business_id=? AND p.purchase_date BETWEEN ? AND ? ORDER BY p.purchase_date DESC,p.id DESC
            """,
                List.of(
                        businessId,
                        from == null ? LocalDate.of(1900, 1, 1) : from,
                        to == null ? LocalDate.of(9999, 12, 31) : to),
                page,
                size);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> catalog(long businessId) {
        support.requireOwnedBusiness(businessId);
        return Map.of(
                "ingredients",
                db.rows(
                        "SELECT id,name,base_unit,inventory_tracking_enabled FROM dukan_khata.ingredients WHERE business_id=? AND active ORDER BY name",
                        businessId),
                "products",
                db.rows(
                        "SELECT id,name,tracking_type,selling_price FROM dukan_khata.products WHERE business_id=? AND active AND inventory_policy='PRODUCT_STOCK'  ORDER BY name",
                        businessId),
                "packages",
                db.rows(
                        "SELECT id,ingredient_id,package_name,quantity_per_package,base_unit FROM dukan_khata.ingredient_packages WHERE business_id=? AND active ORDER BY package_name",
                        businessId));
    }

    record Normalized(
            PurchaseLine line,
            String name,
            String base,
            BigDecimal quantity,
            boolean tracked,
            Long ingredient,
            Long product) {}

    private Normalized normalize(long businessId, PurchaseLine request) {
        boolean ingredient = request.itemType().equals("INGREDIENT");
        var item =
                db.one(
                        "SELECT * FROM dukan_khata."
                                + (ingredient ? "ingredients" : "products")
                                + " WHERE business_id=? AND id=? AND active",
                        businessId,
                        request.itemId());
        String base = ingredient ? textValue(item, "base_unit") : "PIECE";
        require(
                ingredient || "PRODUCT_STOCK".equals(textValue(item, "inventory_policy")),
                "Only quantity-based products can be purchased as resale stock");
        BigDecimal quantity = request.quantity();
        if ("PACKAGE".equals(request.unit())) {
            require(ingredient && request.packageId() != null, "Select an ingredient package");
            var ingredientPackage =
                    db.one(
                            "SELECT * FROM dukan_khata.ingredient_packages WHERE business_id=? AND ingredient_id=? AND id=? AND active",
                            businessId,
                            request.itemId(),
                            request.packageId());
            require(
                    base.equals(textValue(ingredientPackage, "base_unit")),
                    "Package unit mismatch");
            quantity = quantity.multiply(decimalValue(ingredientPackage, "quantity_per_package"));
        } else {
            require(request.packageId() == null, "Package is only valid for PACKAGE unit");
            if ("LITRE".equals(request.unit()) && base.equals("ML")
                    || "KG".equals(request.unit()) && base.equals("GRAM")) {
                quantity = quantity.multiply(BigDecimal.valueOf(1000));
            } else {
                require(base.equals(request.unit()), "Incompatible quantity unit");
            }
        }
        try {
            quantity = quantity.setScale(base.equals("PIECE") ? 0 : 3, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw invalid("Quantity cannot be stored exactly in base units");
        }
        require(
                quantity.signum() > 0 && quantity.precision() - quantity.scale() <= 15,
                "Invalid normalized quantity");
        return new Normalized(
                request,
                textValue(item, "name"),
                base,
                quantity,
                !ingredient || booleanValue(item, "inventory_tracking_enabled"),
                ingredient ? request.itemId() : null,
                ingredient ? null : request.itemId());
    }

    @Transactional
    public Map<String, Object> create(long businessId, Purchase request) {
        support.lockActiveBusiness(businessId);
        Long replay =
                support.findRecordedRequest(businessId, "PURCHASE", request.requestId(), request);
        if (replay != null) {
            return load(businessId, replay);
        }
        List<Normalized> lines = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        long total = 0;
        for (var line : request.items()) {
            require(
                    seen.add(line.itemType() + ":" + line.itemId()),
                    "Combine duplicate items into one purchase line");
            lines.add(normalize(businessId, line));
            total = money(Math.addExact(total, line.lineTotalPaise()));
        }
        long id =
                db.insert(
                        "INSERT INTO dukan_khata.purchases(business_id,purchase_date,supplier_name,invoice_number,notes,total_paise,request_id,created_by) VALUES (?,?,?,?,?,?,?,?)",
                        businessId,
                        request.purchaseDate(),
                        request.supplierName(),
                        request.invoiceNumber(),
                        request.notes(),
                        total,
                        request.requestId(),
                        support.currentUserId());
        for (var line : lines) {
            var lineRequest = line.line();
            BigDecimal cost =
                    rupees(lineRequest.lineTotalPaise())
                            .divide(line.quantity(), 8, RoundingMode.HALF_UP);
            require(cost.precision() <= 20, "Purchase unit cost exceeds database precision");
            Long inventory = null, movement = null;
            BigDecimal before = null, after = null;
            if (line.tracked()) {
                var inventoryRow =
                        support.inventory(
                                businessId,
                                lineRequest.itemType(),
                                lineRequest.itemId(),
                                line.base(),
                                true);
                StockCalculationResult result;
                try {
                    result = support.stock.calculateStockIn(
                                decimalValue(inventoryRow, "current_quantity"),
                                decimalValue(inventoryRow, "average_unit_cost"),
                                line.quantity(),
                                rupees(lineRequest.lineTotalPaise()),
                                BaseUnit.valueOf(line.base()));
                } catch (IllegalArgumentException invalidCost) {
                    throw invalid("Check the purchase quantity and unit cost precision");
                }
                inventory = longValue(inventoryRow, "id");
                before = result.averageUnitCostBefore();
                after = result.averageUnitCostAfter();
                cost = result.movementUnitCost();
                movement =
                        support.movement(
                                businessId,
                                inventoryRow,
                                "PURCHASE",
                                "PURCHASE",
                                id,
                                result,
                                "Purchase #" + id);
            }
            db.insert(
                    """
                INSERT INTO dukan_khata.purchase_items(business_id,purchase_id,item_type,ingredient_id,product_id,package_id,item_name,entered_quantity,entered_unit,base_unit,base_quantity,line_total_paise,unit_cost,tracked,inventory_item_id,stock_movement_id,average_cost_before,average_cost_after)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                    businessId,
                    id,
                    lineRequest.itemType(),
                    line.ingredient(),
                    line.product(),
                    lineRequest.packageId(),
                    line.name(),
                    lineRequest.quantity(),
                    lineRequest.unit(),
                    line.base(),
                    line.quantity(),
                    lineRequest.lineTotalPaise(),
                    cost,
                    line.tracked(),
                    inventory,
                    movement,
                    before,
                    after);
        }
        expenses.purchaseExpense(businessId, id, request, total);
        support.recordCompletedRequest(businessId, "PURCHASE", request.requestId(), request, id);
        support.cache.evictInventoryCaches(businessId);
        return load(businessId, id);
    }

    @Transactional
    public Map<String, Object> cancel(long businessId, long id, Reason reason) {
        support.lockActiveBusiness(businessId);
        var purchase = load(businessId, id);
        if ("CANCELLED".equals(textValue(purchase, "status"))) {
            return purchase;
        }
        long expense =
                db.number(
                        "SELECT id FROM dukan_khata.expenses WHERE business_id=? AND purchase_id=?",
                        businessId,
                        id);
        expenses.cancelLinked(businessId, expense, reason.reason());
        for (var line :
                db.rows(
                        "SELECT * FROM dukan_khata.purchase_items WHERE business_id=? AND purchase_id=? AND tracked ORDER BY id",
                        businessId,
                        id)) {
            support.reverse(
                    businessId,
                    line,
                    "RETURN_OUT",
                    "PURCHASE_REVERSAL",
                    id,
                    decimalValue(line, "average_cost_before"),
                    reason.reason());
        }
        db.write(
                "UPDATE dukan_khata.purchases SET status='CANCELLED',cancelled_at=now(),cancellation_reason=? WHERE business_id=? AND id=?",
                reason.reason(),
                businessId,
                id);
        support.cache.evictInventoryCaches(businessId);
        return load(businessId, id);
    }
}
