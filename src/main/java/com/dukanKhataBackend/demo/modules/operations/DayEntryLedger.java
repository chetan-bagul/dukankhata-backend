package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.DayEntryRequests.*;
import static com.dukanKhataBackend.demo.modules.operations.LedgerRequests.Production;
import static com.dukanKhataBackend.demo.modules.operations.LedgerRequests.Reason;
import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.*;

import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import com.dukanKhataBackend.demo.modules.inventory.calculation.StockIssuePreview;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

/** Records daily sales and production as additional revisions and links the customer credit they cover. */
@Service
public class DayEntryLedger {
    private final LedgerSupport support;
    private final LedgerStore db;
    private final ProductionLedger production;
    private final CustomerCreditLedger credit;

    public DayEntryLedger(
            LedgerSupport support, ProductionLedger production, CustomerCreditLedger credit) {
        this.support = support;
        this.db = support.db;
        this.production = production;
        this.credit = credit;
    }

    static final long MAX_MONEY = 99999999999999L;

    static long bounded(long amount) {
        require(amount >= 0 && amount <= MAX_MONEY, "Amount out of range");
        return amount;
    }

    static long add(long left, long right) {
        try {
            return bounded(Math.addExact(left, right));
        } catch (ArithmeticException e) {
            throw invalid("Amount out of range");
        }
    }

    static Long soldCost(Long total, Long yield, Long sold) {
        if (sold == null) {
            return null;
        }
        require(
                yield != null && sold >= 0 && sold <= yield,
                "Sold servings require actual yield and cannot exceed it");
        if (sold == 0) {
            return 0L;
        }
        if (total == null) {
            return null;
        }
        return BigDecimal.valueOf(total)
                .multiply(BigDecimal.valueOf(sold))
                .divide(BigDecimal.valueOf(yield), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    record ProductionLine(
            Produced input, Production request, ProductionLedger.Plan plan, Long soldCost) {}

    record SaleLine(
            Sold input,
            Map<String, Object> product,
            Map<String, Object> inventory,
            long sellingPrice,
            long revenue,
            Long cost,
            String method,
            List<CupUse> uses) {}

    record CupUse(long ingredient, String unit, BigDecimal amount) {}

    // Negative IDs are preview-only keys for absent inventory, separate from real rows.
    private void missing(
            Map<Long, Map<String, Object>> stock,
            long id,
            boolean product,
            String name,
            String unit,
            BigDecimal amount) {
        long key = -(id * 2 + (product ? 1 : 0));
        accumulate(
                stock,
                Map.of("id", key, "base_unit", unit, "current_quantity", BigDecimal.ZERO),
                name,
                amount);
    }

    record Preview(
            long revision,
            List<ProductionLine> batches,
            List<SaleLine> sales,
            long estimate,
            long saleRevenue,
            long knownProduction,
            Long totalProduction,
            long knownCogs,
            Long cogs,
            boolean sufficient,
            List<Map<String, Object>> stock) {}

    private long revision(long businessId, LocalDate date) {
        return db.number(
                "SELECT COALESCE(max(revision),0) FROM dukan_khata.day_entries WHERE business_id=? AND business_date=?",
                businessId,
                date);
    }

    private Production child(Entry entry, Produced line) {
        UUID key =
                UUID.nameUUIDFromBytes(
                        ("day-entry:" + entry.requestId() + ":" + line.productId())
                                .getBytes(StandardCharsets.UTF_8));
        return new Production(
                key,
                line.productId(),
                entry.businessDate(),
                line.batchCount(),
                line.actualServings(),
                line.expectedRecipeVersion(),
                entry.notes());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> catalog(long businessId) {
        support.requireOwnedBusiness(businessId);
        return Map.of(
                "products",
                db.rows(
                        """
            SELECT p.id,p.name,p.inventory_policy,p.estimated_unit_cost,p.tracking_type,p.selling_unit,p.selling_price,
                   r.version AS recipe_version,r.batch_unit,r.servings_per_batch,
                   r.batch_calculation_mode,r.usable_output_volume_ml,r.serving_size_ml,
                   i.current_quantity AS available_quantity
            FROM dukan_khata.products p
            LEFT JOIN dukan_khata.product_recipes r ON r.business_id=p.business_id AND r.product_id=p.id AND r.active
            LEFT JOIN dukan_khata.inventory_items i ON i.business_id=p.business_id AND i.product_id=p.id
            WHERE p.business_id=? AND p.active ORDER BY p.name,p.id
            """,
                        businessId));
    }

    private static final LocalDate FIRST = LocalDate.of(1900, 1, 1),
            LAST = LocalDate.of(9999, 12, 31);

    LocalDate from(LocalDate x) {
        return x == null ? FIRST : x;
    }

    LocalDate to(LocalDate x) {
        return x == null ? LAST : x;
    }

    private void date(LocalDate value) {
        require(
                value != null && !value.isBefore(FIRST) && !value.isAfter(LAST),
                "Invalid business date");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> list(
            long businessId, LocalDate from, LocalDate to, int page, int size) {
        support.requireOwnedBusiness(businessId);
        return support.page(
                "SELECT * FROM dukan_khata.day_entries WHERE business_id=? AND business_date BETWEEN ? AND ? ORDER BY business_date DESC,revision DESC",
                List.of(businessId, from(from), to(to)),
                page,
                size);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(long businessId, LocalDate from, LocalDate to) {
        support.requireOwnedBusiness(businessId);
        return db.one(
                """
            SELECT count(*) AS entry_count,COALESCE(sum(reported_sales_paise),0) AS reported_sales_paise,
              COALESCE(sum(collection_paise),0) AS collection_paise,
              COALESCE(sum(cash_paise),0) AS cash_paise,COALESCE(sum(upi_paise),0) AS upi_paise,
              COALESCE(sum(credit_given_paise),0) AS credit_given_paise,
              COALESCE(sum(credit_received_paise),0) AS credit_received_paise,
              COALESCE(sum(cash_advance_paise),0) AS cash_advance_paise,
              COALESCE(sum(collection_paise-cash_advance_paise),0) AS net_collection_paise,
              COALESCE(sum(credit_received_cash_paise),0) AS credit_received_cash_paise,
              COALESCE(sum(credit_received_upi_paise),0) AS credit_received_upi_paise,
              COALESCE(sum(credit_received_bank_paise),0) AS credit_received_bank_paise,
              COALESCE(sum(estimated_production_revenue_paise),0) AS estimated_production_revenue_paise,
              COALESCE(sum(quantity_sales_revenue_paise),0) AS quantity_sales_revenue_paise,
              COALESCE(sum(known_production_cost_paise),0) AS known_production_cost_paise,
              CASE WHEN count(*) FILTER (WHERE production_cost_paise IS NULL)=0 THEN COALESCE(sum(production_cost_paise),0) END AS production_cost_paise,
              COALESCE(sum(known_cogs_paise),0) AS known_cogs_paise,
              CASE WHEN count(*) FILTER (WHERE cogs_paise IS NULL)=0 THEN COALESCE(sum(cogs_paise),0) END AS cogs_paise
            FROM dukan_khata.day_entries WHERE business_id=? AND business_date BETWEEN ? AND ? AND status='ACTIVE'
            """,
                businessId,
                from(from),
                to(to));
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String, Object> day(long businessId, LocalDate date) {
        return day(businessId, date, null);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String, Object> day(long businessId, LocalDate date, Long beforeRevision) {
        support.requireOwnedBusiness(businessId);
        ReadWindow.validate(beforeRevision, 100);
        date(date);
        var result = new LinkedHashMap<String, Object>();
        result.put("revision", revision(businessId, date));
        var page = ReadWindow.page(db.rows("""
                SELECT * FROM dukan_khata.day_entries WHERE business_id=? AND business_date=?
                AND revision < ? ORDER BY revision DESC LIMIT 101
                """, businessId, date, beforeRevision == null ? Long.MAX_VALUE : beforeRevision),
                100, row -> longValue(row, "revision"));
        result.put("entries", page.content());
        result.put("has_more", page.hasMore());
        result.put("next_before_revision", page.nextCursor());
        result.put(
                "expenses",
                db.one(
                        """
            SELECT COALESCE(sum(amount_paise) FILTER(WHERE category_type='OPERATING_EXPENSE'),0) AS operating_paise,
                COALESCE(sum(amount_paise) FILTER(WHERE category_type='INVENTORY_PURCHASE'),0) AS inventory_purchase_paise
            FROM dukan_khata.expenses WHERE business_id=? AND expense_date=? AND status='ACTIVE'
            """,
                        businessId,
                        date));
        result.put("credit_ledger", credit.dailyView(businessId, date));
        return result;
    }

    private Preview calculate(
            long businessId, Entry request, CustomerCreditLedger.Pending pending) {
        date(request.businessDate());
        require(
                request.production() != null && request.sales() != null,
                "Production and sales lists required");
        require(
                !request.production().isEmpty()
                        || !request.sales().isEmpty()
                        || request.cashPaise() > 0
                        || request.upiPaise() > 0
                        || request.creditGivenPaise() > 0
                        || request.creditReceivedPaise() > 0
                        || (pending != null && pending.advances() > 0),
                "Add production, sales or collections");
        bounded(add(add(request.cashPaise(), request.upiPaise()), request.creditGivenPaise()));
        bounded(add(add(request.cashPaise(), request.upiPaise()), request.creditReceivedPaise()));
        var issues = new StockIssuePreview(support.stock);
        Set<Long> products = new HashSet<>();
        List<ProductionLine> batches = new ArrayList<>();
        List<SaleLine> sales = new ArrayList<>();
        Map<Long, Map<String, Object>> stock = new LinkedHashMap<>();
        long estimatedProductionRevenue = 0, revenue = 0, knownProductionCost = 0, knownCogs = 0;
        boolean productionCostComplete = true, salesCostComplete = true, sufficientStock = true;
        for (Produced line : request.production()) {
            require(products.add(line.productId()), "Combine duplicate products into one line");
            Production child = child(request, line);
            var plan = production.calculate(businessId, child, issues);
            Long batchCogs =
                    soldCost(plan.total(), line.actualServings(), line.actualSoldServings());
            estimatedProductionRevenue = add(estimatedProductionRevenue, plan.revenue());
            knownProductionCost = add(knownProductionCost, plan.known());
            if (plan.total() == null) {
                productionCostComplete = false;
            }
            if (batchCogs == null) {
                salesCostComplete = false;
            } else {
                knownCogs = add(knownCogs, batchCogs);
            }
            batches.add(new ProductionLine(line, child, plan, batchCogs));
            for (var ingredient : plan.lines()) {
                if (ingredient.tracked()) {
                    if (ingredient.inventory() == null) {
                        missing(
                                stock,
                                ingredient.ingredientId(),
                                false,
                                ingredient.name(),
                                ingredient.unit(),
                                ingredient.quantity());
                        sufficientStock = false;
                        continue;
                    }
                    accumulate(
                            stock,
                            ingredient.inventory(),
                            ingredient.name(),
                            ingredient.quantity());
                }
            }
            sufficientStock &= plan.sufficient();
        }
        for (Sold line : request.sales()) {
            require(products.add(line.productId()), "Combine duplicate products into one line");
            var product =
                    db.one(
                            "SELECT * FROM dukan_khata.products WHERE business_id=? AND id=? AND active AND tracking_type='QUANTITY_BASED' FOR SHARE",
                            businessId,
                            line.productId());
            String policy = textValue(product, "inventory_policy");
            var inventory =
                    "PRODUCT_STOCK".equals(policy)
                            ? support.inventory(
                                    businessId, "PRODUCT", line.productId(), "PIECE", false)
                            : null;
            BigDecimal count = BigDecimal.valueOf(line.quantity());
            long selling = paise(decimalValue(product, "selling_price"));
            long sale = FinancialMath.revenue(selling, line.quantity());
            Long cost = null;
            String method;
            List<CupUse> uses = new ArrayList<>();
            switch (policy) {
                case "PRODUCT_STOCK" -> {
                    method = "INVENTORY_COST";
                    if (inventory == null) {
                        missing(
                                stock,
                                line.productId(),
                                true,
                                textValue(product, "name"),
                                "PIECE",
                                count);
                    } else {
                        cost = bounded(issuePaise(issues, inventory, count));
                        accumulate(stock, inventory, textValue(product, "name"), count);
                    }
                }
                case "NO_TRACKING" -> {
                    var estimate = decimalValue(product, "estimated_unit_cost");
                    method = estimate == null ? "UNKNOWN" : "ESTIMATED_COST";
                    if (estimate != null) {
                        cost = bounded(paise(count.multiply(estimate)));
                    }
                }
                case "RECIPE_BASED" -> {
                    method = "RECIPE_COST";
                    var parts =
                            db.rows(
                                    """
                        SELECT i.id,i.name,i.base_unit,i.active,i.inventory_tracking_enabled,c.amount
                        FROM dukan_khata.cup_ingredients c JOIN dukan_khata.ingredients i ON i.id=c.ingredient_id
                        WHERE c.product_id=? AND i.business_id=? ORDER BY i.id
                        """,
                                    line.productId(),
                                    businessId);
                    require(
                            !parts.isEmpty(),
                            "Missing per-serving recipe for " + textValue(product, "name"));
                    long sum = 0;
                    for (var part : parts) {
                        require(
                                booleanValue(part, "active")
                                        && booleanValue(part, "inventory_tracking_enabled"),
                                "Enable tracking for " + textValue(part, "name"));
                        long ingredientId = longValue(part, "id");
                        String unit = textValue(part, "base_unit");
                        var qty = decimalValue(part, "amount").multiply(count);
                        var ingredient =
                                support.inventory(
                                        businessId, "INGREDIENT", ingredientId, unit, false);
                        if (ingredient == null) {
                            missing(stock, ingredientId, false, textValue(part, "name"), unit, qty);
                            continue;
                        }
                        accumulate(stock, ingredient, textValue(part, "name"), qty);
                        uses.add(new CupUse(ingredientId, unit, qty));
                        sum = add(sum, bounded(issuePaise(issues, ingredient, qty)));
                    }
                    if (uses.size() == parts.size()) {
                        cost = sum;
                    }
                }
                default -> throw invalid("Invalid inventory policy");
            }
            if (cost == null) {
                salesCostComplete = false;
            }
            revenue = add(revenue, sale);
            if (cost != null) {
                knownCogs = add(knownCogs, cost);
            }
            sales.add(new SaleLine(line, product, inventory, selling, sale, cost, method, uses));
        }
        // Credit items are a subset of the quantities entered once in Day Entry.
        if (pending != null) {
            Map<Long, Long> covered = new HashMap<>();
            for (var line : sales) {
                covered.put(line.input().productId(), line.input().quantity());
            }
            for (var line : batches) {
                Long sold = line.input().actualSoldServings(),
                        yield = line.input().actualServings();
                covered.put(
                        line.input().productId(),
                        sold != null ? sold : yield != null ? yield : line.plan().estimated());
            }
            for (var item : pending.quantities().entrySet()) {
                require(
                        covered.getOrDefault(item.getKey(), 0L) >= item.getValue(),
                        "Include all pending credit product quantities in this day entry (product #"
                                + item.getKey()
                                + ", minimum "
                                + item.getValue()
                                + ")");
            }
        }
        for (var row : stock.values()) {
            boolean sufficient =
                    decimalValue(row, "available_quantity")
                                    .compareTo(decimalValue(row, "required_quantity"))
                            >= 0;
            row.put("sufficient", sufficient);
            sufficientStock &= sufficient;
        }
        return new Preview(
                revision(businessId, request.businessDate()),
                batches,
                sales,
                estimatedProductionRevenue,
                revenue,
                knownProductionCost,
                productionCostComplete ? knownProductionCost : null,
                knownCogs,
                salesCostComplete ? knownCogs : null,
                sufficientStock,
                new ArrayList<>(stock.values()));
    }

    private void accumulate(
            Map<Long, Map<String, Object>> stock,
            Map<String, Object> inventory,
            String name,
            BigDecimal qty) {
        long id = longValue(inventory, "id");
        var row =
                stock.computeIfAbsent(
                        id,
                        k -> {
                            var item = new LinkedHashMap<String, Object>();
                            item.put("inventory_item_id", id);
                            item.put("name", name);
                            item.put("base_unit", textValue(inventory, "base_unit"));
                            item.put(
                                    "available_quantity",
                                    decimalValue(inventory, "current_quantity"));
                            item.put("required_quantity", BigDecimal.ZERO);
                            return item;
                        });
        row.put("required_quantity", decimalValue(row, "required_quantity").add(qty));
    }

    @Transactional
    public Map<String, Object> preview(long businessId, Entry request) {
        support.lockActiveBusiness(businessId);
        return previewData(businessId, request, credit.verify(businessId, request));
    }

    private Map<String, Object> previewData(
            long businessId, Entry request, CustomerCreditLedger.Pending pending) {
        Preview preview = calculate(businessId, request, pending);
        var response = new LinkedHashMap<String, Object>();
        if (pending != null) {
            response.put("credit_ledger", pending.view());
        }
        response.put("revision", preview.revision());
        response.put("sufficient_stock", preview.sufficient());
        response.put("stock", preview.stock());
        response.put("estimated_production_revenue_paise", preview.estimate());
        response.put("quantity_sales_revenue_paise", preview.saleRevenue());
        response.put("known_production_cost_paise", preview.knownProduction());
        response.put("production_cost_paise", preview.totalProduction());
        response.put("known_cogs_paise", preview.knownCogs());
        response.put("cogs_paise", preview.cogs());
        response.put(
                "production",
                preview.batches().stream()
                        .map(
                                l -> {
                                    var row = new LinkedHashMap<String, Object>();
                                    row.put("product_id", l.input().productId());
                                    row.put("product_name", textValue(l.plan().product(), "name"));
                                    row.put(
                                            "recipe_version",
                                            longValue(l.plan().recipe(), "version"));
                                    row.put(
                                            "batch_unit",
                                            textValue(l.plan().recipe(), "batch_unit"));
                                    row.put("estimated_servings", l.plan().estimated());
                                    row.put("total_cost_paise", l.plan().total());
                                    row.put("estimated_revenue_paise", l.plan().revenue());
                                    row.put("sufficient", l.plan().sufficient());
                                    return row;
                                })
                        .toList());
        response.put(
                "sales",
                preview.sales().stream()
                        .map(
                                l -> {
                                    var row = new LinkedHashMap<String, Object>();
                                    row.put("product_id", l.input().productId());
                                    row.put("product_name", textValue(l.product(), "name"));
                                    row.put("quantity", l.input().quantity());
                                    row.put("revenue_paise", l.revenue());
                                    row.put("cost_method", l.method());
                                    row.put("cogs_paise", l.cost());
                                    row.put(
                                            "available_quantity",
                                            l.inventory() == null
                                                    ? null
                                                    : decimalValue(
                                                            l.inventory(), "current_quantity"));
                                    return row;
                                })
                        .toList());
        return response;
    }

    private Map<String, Object> load(long businessId, long id) {
        var row =
                db.one(
                        "SELECT * FROM dukan_khata.day_entries WHERE business_id=? AND id=?",
                        businessId,
                        id);
        row.put(
                "production",
                db.rows(
                        """
            SELECT p.*,l.actual_sold_servings,l.sold_servings_cost_paise FROM dukan_khata.day_entry_production l
            JOIN dukan_khata.production_batches p ON p.business_id=l.business_id AND p.id=l.production_batch_id
            WHERE l.business_id=? AND l.day_entry_id=? ORDER BY p.id
            """,
                        businessId,
                        id));
        row.put(
                "sales",
                db.rows(
                        "SELECT * FROM dukan_khata.day_entry_sales WHERE business_id=? AND day_entry_id=? ORDER BY id",
                        businessId,
                        id));
        return row;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(long businessId, long id) {
        support.requireOwnedBusiness(businessId);
        return load(businessId, id);
    }

    @Transactional
    public Map<String, Object> create(long businessId, Entry request) {
        support.lockActiveBusiness(businessId);
        Object replayPayload =
                request.creditLedgerToken() == null ? request.legacyPayload() : request;
        Long replay =
                support.findRecordedRequest(
                        businessId, "DAY_ENTRY", request.requestId(), replayPayload);
        if (replay != null) {
            return load(businessId, replay);
        }
        if (revision(businessId, request.businessDate()) != request.expectedDailyRevision()) {
            throw new DuplicateResourceException(
                    "Day has changed. Preview again; enter only additional quantities.");
        }
        for (var line : request.production()) {
            require(line.expectedRecipeVersion() != null, "Preview recipe before saving");
        }
        return saveEntry(
                businessId, request, credit.verify(businessId, request), replayPayload, false);
    }

    private Map<String, Object> saveEntry(
            long businessId,
            Entry request,
            CustomerCreditLedger.Pending pending,
            Object replayPayload,
            boolean correction) {
        Preview preview = calculate(businessId, request, pending);
        require(preview.sufficient(), "Insufficient tracked stock. Nothing was saved.");
        long id =
                db.insert(
                        """
            INSERT INTO dukan_khata.day_entries(business_id,business_date,revision,request_id,cash_paise,upi_paise,credit_given_paise,credit_received_paise,
                estimated_production_revenue_paise,quantity_sales_revenue_paise,known_production_cost_paise,production_cost_paise,known_cogs_paise,cogs_paise,notes,created_by,credit_ledger_linked,cash_advance_paise,credit_received_cash_paise,credit_received_upi_paise,credit_received_bank_paise)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,
                        businessId,
                        request.businessDate(),
                        preview.revision() + 1,
                        request.requestId(),
                        request.cashPaise(),
                        request.upiPaise(),
                        request.creditGivenPaise(),
                        request.creditReceivedPaise(),
                        preview.estimate(),
                        preview.saleRevenue(),
                        preview.knownProduction(),
                        preview.totalProduction(),
                        preview.knownCogs(),
                        preview.cogs(),
                        request.notes(),
                        support.currentUserId(),
                        pending != null,
                        pending == null ? 0 : pending.advances(),
                        pending == null ? 0 : pending.cash(),
                        pending == null ? 0 : pending.upi(),
                        pending == null ? 0 : pending.bank());
        saveProductionBatches(businessId, id, preview.batches());
        saveSales(businessId, id, preview.sales());

        if (correction) {
            credit.relink(businessId, id, pending);
        } else {
            credit.link(businessId, request.businessDate(), id, pending);
        }
        support.recordCompletedRequest(
                businessId, "DAY_ENTRY", request.requestId(), replayPayload, id);
        support.cache.evictInventoryCaches(businessId);
        return load(businessId, id);
    }

    private void saveProductionBatches(
            long businessId, long dayEntryId, List<ProductionLine> batches) {
        for (var batch : batches) {
            // The proxied production service joins the enclosing transaction and rechecks the
            // stock.
            var saved = production.create(businessId, batch.request());
            long batchId = longValue(saved, "id");
            require(
                    longValue(saved, "known_cost_paise") == batch.plan().known(),
                    "Production cost changed. Preview again.");
            db.write(
                    "INSERT INTO dukan_khata.day_entry_production(business_id,day_entry_id,production_batch_id,actual_sold_servings,sold_servings_cost_paise) VALUES (?,?,?,?,?)",
                    businessId,
                    dayEntryId,
                    batchId,
                    batch.input().actualSoldServings(),
                    batch.soldCost());
        }
    }

    private void saveSales(long businessId, long dayEntryId, List<SaleLine> sales) {
        for (var sale : sales) {
            if (!sale.method().equals("INVENTORY_COST")) {
                long usedCost = 0;
                for (var use : sale.uses()) {
                    var ingredient =
                            support.inventory(
                                    businessId, "INGREDIENT", use.ingredient(), use.unit(), false);
                    require(ingredient != null, "Ingredient stock missing");
                    var result =
                            support.stock.calculateStockOut(
                                    decimalValue(ingredient, "current_quantity"),
                                    decimalValue(ingredient, "average_unit_cost"),
                                    use.amount(),
                                    BaseUnit.valueOf(use.unit()));
                    usedCost = add(usedCost, paise(result.movementValue()));
                    support.movement(
                            businessId,
                            ingredient,
                            "PRODUCTION_CONSUMPTION",
                            "CUP_SALE",
                            dayEntryId,
                            result,
                            "Day entry #" + dayEntryId + " product #" + sale.input().productId());
                }
                if (!sale.uses().isEmpty()) {
                    require(usedCost == sale.cost(), "Ingredient cost changed. Preview again.");
                }
                db.insert(
                        """
                    INSERT INTO dukan_khata.day_entry_sales(business_id,day_entry_id,product_id,product_name,quantity,
                        selling_price_paise,revenue_paise,average_unit_cost,cogs_paise,cost_method)
                    VALUES (?,?,?,?,?,?,?,?,?,?)
                    """,
                        businessId,
                        dayEntryId,
                        sale.input().productId(),
                        textValue(sale.product(), "name"),
                        sale.input().quantity(),
                        sale.sellingPrice(),
                        sale.revenue(),
                        decimalValue(sale.product(), "estimated_unit_cost"),
                        sale.cost(),
                        sale.method());
                continue;
            }
            var inventory =
                    support.inventory(
                            businessId, "PRODUCT", sale.input().productId(), "PIECE", false);
            require(inventory != null, "Inventory item not found");
            var result =
                    support.stock.calculateStockOut(
                            decimalValue(inventory, "current_quantity"),
                            decimalValue(inventory, "average_unit_cost"),
                            BigDecimal.valueOf(sale.input().quantity()),
                            BaseUnit.PIECE);
            require(
                    paise(result.movementValue()) == sale.cost(),
                    "Sale cost changed. Preview again.");
            long movement =
                    support.movement(
                            businessId,
                            inventory,
                            "PRODUCT_SALE",
                            "DAY_ENTRY",
                            dayEntryId,
                            result,
                            "Day entry #" + dayEntryId);
            db.insert(
                    """
                INSERT INTO dukan_khata.day_entry_sales(business_id,day_entry_id,product_id,product_name,quantity,selling_price_paise,revenue_paise,average_unit_cost,cogs_paise,inventory_item_id,stock_movement_id)
                VALUES (?,?,?,?,?,?,?,?,?,?,?)
                """,
                    businessId,
                    dayEntryId,
                    sale.input().productId(),
                    textValue(sale.product(), "name"),
                    sale.input().quantity(),
                    sale.sellingPrice(),
                    sale.revenue(),
                    result.movementUnitCost(),
                    sale.cost(),
                    longValue(inventory, "id"),
                    movement);
        }
    }

    /** Correct a mistaken entry only, with an auditable reversal and no later stock activity. */
    @Transactional
    public Map<String, Object> cancel(long businessId, long id, Reason request) {
        support.lockActiveBusiness(businessId);
        var entry = load(businessId, id);
        if ("CANCELLED".equals(textValue(entry, "status"))) {
            return entry;
        }
        require(
                db.number(
                                "SELECT count(*) FROM dukan_khata.financial_adjustments WHERE business_id=? AND day_entry_id=? AND voided_at IS NULL",
                                businessId,
                                id)
                        == 0,
                "Reverse financial adjustments before cancelling this day.");
        // Group this entry's original movements. Multiple production batches may share an
        // ingredient.
        var movements =
                db.rows(
                        """
            SELECT m.* FROM dukan_khata.stock_movements m
            WHERE m.business_id=? AND ((m.reference_type='CUP_SALE' AND m.reference_id=?) OR m.id IN (
              SELECT stock_movement_id FROM dukan_khata.day_entry_sales WHERE business_id=? AND day_entry_id=?
              UNION SELECT i.stock_movement_id FROM dukan_khata.production_batch_ingredients i
              JOIN dukan_khata.day_entry_production p ON p.business_id=i.business_id AND p.production_batch_id=i.batch_id
              WHERE p.business_id=? AND p.day_entry_id=? AND i.tracked))
            ORDER BY m.inventory_item_id,m.id
            """,
                        businessId,
                        id,
                        businessId,
                        id,
                        businessId,
                        id);
        Map<Long, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (var m : movements) {
            grouped.computeIfAbsent(longValue(m, "inventory_item_id"), k -> new ArrayList<>())
                    .add(m);
        }
        for (var group : grouped.entrySet()) {
            var originals = group.getValue();
            long inventoryItemId = group.getKey(), first = longValue(originals.getFirst(), "id");
            var actual =
                    db.rows(
                            "SELECT * FROM dukan_khata.stock_movements WHERE business_id=? AND inventory_item_id=? AND id>=? ORDER BY id",
                            businessId,
                            inventoryItemId,
                            first);
            require(
                    actual.stream()
                            .map(x -> longValue(x, "id"))
                            .toList()
                            .equals(originals.stream().map(x -> longValue(x, "id")).toList()),
                    "Cannot cancel after later stock movements; use an audited manual correction");
            var inventory =
                    db.one(
                            "SELECT * FROM dukan_khata.inventory_items WHERE business_id=? AND id=?",
                            businessId,
                            inventoryItemId);
            var before = decimalValue(inventory, "current_quantity");
            var delta =
                    originals.stream()
                            .map(x -> decimalValue(x, "quantity").negate())
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
            require(
                    before.compareTo(decimalValue(originals.getLast(), "quantity_after")) == 0,
                    "Stock changed; cancellation unsafe");
            BigDecimal avg = decimalValue(originals.getFirst(), "unit_cost");
            support.movement(
                    businessId,
                    inventory,
                    "RETURN_IN",
                    "DAY_ENTRY_REVERSAL",
                    id,
                    before,
                    delta,
                    before.add(delta),
                    avg,
                    avg,
                    originals.stream().map(LedgerSupport::originalMovementValue)
                            .reduce(BigDecimal.ZERO, BigDecimal::add),
                    request.reason());
        }
        db.write(
                """
            UPDATE dukan_khata.production_batches SET status='CANCELLED',cancelled_at=now(),cancellation_reason=?
            WHERE business_id=? AND id IN (SELECT production_batch_id FROM dukan_khata.day_entry_production WHERE business_id=? AND day_entry_id=?)
            """,
                request.reason(),
                businessId,
                businessId,
                id);
        db.write(
                "UPDATE dukan_khata.day_entries SET status='CANCELLED',cancelled_at=now(),cancellation_reason=? WHERE business_id=? AND id=?",
                request.reason(),
                businessId,
                id);
        credit.unlink(businessId, id);
        support.cache.evictInventoryCaches(businessId);
        return load(businessId, id);
    }

    /** Reverse and re-post in one transaction. The preview always rolls back. */
    @Transactional
    public Map<String, Object> correct(
            long businessId, long id, Correction change, boolean previewOnly) {
        support.lockActiveBusiness(businessId);
        require(id == change.originalId(), "Wrong entry selected");
        Entry request = change.entry();
        Long replay =
                support.findRecordedRequest(businessId, "DAY_EDIT", request.requestId(), change);
        if (replay != null && !previewOnly) {
            return load(businessId, replay);
        }
        require(
                support.findRecordedRequest(businessId, "DAY_ENTRY", request.requestId(), request)
                        == null,
                "Request ID already used");
        var original = load(businessId, id);
        require("ACTIVE".equals(textValue(original, "status")), "Entry is no longer active.");
        require(
                request.businessDate().toString().equals(textValue(original, "business_date")),
                "Entry date cannot change.");
        require(
                revision(businessId, request.businessDate()) == request.expectedDailyRevision(),
                "Day changed. Reload saved entries.");
        for (var line : request.production()) {
            require(line.expectedRecipeVersion() != null, "Preview recipe before saving");
        }
        var linked = credit.transactions(businessId, request.businessDate(), id);
        require(
                linked.sales() == longValue(original, "credit_given_paise")
                        && linked.received() == longValue(original, "credit_received_paise")
                        && linked.advances() == longValue(original, "cash_advance_paise")
                        && linked.sales() == request.creditGivenPaise()
                        && linked.received() == request.creditReceivedPaise(),
                "Existing credit must stay unchanged.");
        cancel(
                businessId,
                id,
                new Reason("Edit " + request.requestId() + ": " + change.reason().trim()));
        if (previewOnly) {
            var result = previewData(businessId, request, linked);
            org.springframework.transaction.interceptor.TransactionAspectSupport
                    .currentTransactionStatus()
                    .setRollbackOnly();
            return result;
        }
        var result = saveEntry(businessId, request, linked, request, true);
        support.recordCompletedRequest(
                businessId, "DAY_EDIT", request.requestId(), change, longValue(result, "id"));
        return result;
    }
}
