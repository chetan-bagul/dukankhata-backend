package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.time.*;
import java.util.*;

/** Builds the dashboard from daily sales, costs, collections, and current balances. */
@Service
public class FinancialReports {
    private final LedgerSupport support;
    private final LedgerStore db;

    public FinancialReports(LedgerSupport support) {
        this.support = support;
        this.db = support.db;
    }

    static void calculate(Map<String, Object> row) {
        FinancialMath.calculate(row);
    }

    private List<Map<String, Object>> days(long businessId, LocalDate start, LocalDate end) {
        var rows =
                db.rows(
                        """
            SELECT * FROM dukan_khata.financial_days
            WHERE business_id=? AND day BETWEEN ? AND ? ORDER BY day
            """,
                        businessId,
                        start,
                        end);
        rows.forEach(FinancialReports::calculate);
        return rows;
    }

    static Map<String, Object> total(List<Map<String, Object>> days) {
        return FinancialMath.total(days);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> summary(long businessId, LocalDate from, LocalDate to) {
        support.requireOwnedBusiness(businessId);
        var today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        var start = from == null ? LocalDate.of(1, 1, 1) : from;
        var end = to == null ? today : to;
        require(!start.isAfter(end), "Invalid date range");
        var report = new LinkedHashMap<String, Object>();
        var history = days(businessId, start, end);
        report.put("days", history);
        Map<String, BigDecimal> months = new TreeMap<>();
        for (var row : history) {
            String month = row.get("day").toString().substring(0, 7);
            months.merge(month, decimalValue(row, "sales"), BigDecimal::add);
        }
        report.put(
                "monthly",
                months.entrySet().stream()
                        .map(row -> Map.of("day", row.getKey(), "sales", row.getValue()))
                        .toList());
        report.put("totals", total(history));
        report.put(
                "uses_estimates",
                db.number(
                                """
            SELECT count(*) FROM dukan_khata.day_entry_sales s JOIN dukan_khata.day_entries e
            ON e.business_id=s.business_id AND e.id=s.day_entry_id
            WHERE e.business_id=? AND e.business_date BETWEEN ? AND ? AND e.status='ACTIVE'
              AND s.cost_method='ESTIMATED_COST'
            """,
                                businessId,
                                start,
                                end)
                        > 0);
        if (from != null && !history.isEmpty()) {
            var before =
                    days(
                            businessId,
                            start.minusDays(end.toEpochDay() - start.toEpochDay() + 1),
                            start.minusDays(1));
            if (!before.isEmpty()) {
                report.put("previous", total(before));
            }
        }
        // Outstanding balances and stock are current, independent of the report dates.
        report.put(
                "balances",
                db.one(
                        """
            WITH customer AS (
              SELECT c.id,c.opening_balance_paise+coalesce(sum(CASE WHEN t.transaction_type='CREDIT'
                THEN t.amount_paise ELSE -t.amount_paise END),0) due
              FROM dukan_khata.credit_customers c LEFT JOIN dukan_khata.customer_credit_transactions t
              ON t.business_id=c.business_id AND t.customer_id=c.id AND t.reversed_at IS NULL
              WHERE c.business_id=? GROUP BY c.id
            ), supplier AS (
              SELECT e.id,e.amount_paise-coalesce(sum(p.amount_paise),0) due
              FROM dukan_khata.expenses e LEFT JOIN dukan_khata.expense_payments p
              ON p.business_id=e.business_id AND p.expense_id=e.id AND p.status='POSTED'
              WHERE e.business_id=? AND e.status='ACTIVE' AND e.category_type='INVENTORY_PURCHASE' GROUP BY e.id
            )
            SELECT coalesce(sum(due),0) outstanding,count(*) FILTER(WHERE due>0) pending_customers,
              (SELECT coalesce(sum(due),0) FROM supplier) supplier_due FROM customer
            """,
                        businessId,
                        businessId));
        report.put(
                "stock",
                db.one(
                        """
            SELECT coalesce(sum(round(current_quantity*average_unit_cost*100)),0) inventory,
              count(*) FILTER(WHERE current_quantity<=minimum_stock_level) low_stock
            FROM dukan_khata.inventory_items v WHERE business_id=?
              AND NOT EXISTS (SELECT 1 FROM dukan_khata.products p WHERE p.id=v.product_id AND p.inventory_policy<>'PRODUCT_STOCK')
            """,
                        businessId));
        report.put(
                "low",
                db.rows(
                        """
            SELECT coalesce(i.name,p.name) name,s.current_quantity quantity,s.base_unit unit
            FROM dukan_khata.inventory_items s
            LEFT JOIN dukan_khata.ingredients i ON i.business_id=s.business_id AND i.id=s.ingredient_id
            LEFT JOIN dukan_khata.products p ON p.business_id=s.business_id AND p.id=s.product_id
            WHERE s.business_id=? AND (p.id IS NULL OR p.inventory_policy='PRODUCT_STOCK') AND s.current_quantity<=s.minimum_stock_level ORDER BY name
            """,
                        businessId));
        report.put(
                "categories",
                db.rows(
                        """
            SELECT c.name,sum(e.amount_paise) amount FROM dukan_khata.expenses e
            JOIN dukan_khata.expense_categories c ON c.id=e.category_id AND c.business_id=e.business_id
            WHERE e.business_id=? AND e.expense_date BETWEEN ? AND ? AND e.status='ACTIVE'
            AND e.category_type='OPERATING_EXPENSE' GROUP BY c.name ORDER BY amount DESC
            """,
                        businessId,
                        start,
                        end));
        report.put(
                "products",
                db.rows(
                        """
            WITH lines AS (
              SELECT s.product_id,s.product_name name,0 version,s.quantity qty,s.revenue_paise revenue,s.cogs_paise cost
              FROM dukan_khata.day_entry_sales s JOIN dukan_khata.day_entries e
              ON s.business_id=e.business_id AND s.day_entry_id=e.id
              WHERE e.business_id=? AND e.business_date BETWEEN ? AND ? AND e.status='ACTIVE'
              UNION ALL
              SELECT p.product_id,p.product_name,p.recipe_version,l.actual_sold_servings,
                l.actual_sold_servings*p.selling_price_paise,l.sold_servings_cost_paise
              FROM dukan_khata.production_batches p JOIN dukan_khata.day_entry_production l
              ON p.business_id=l.business_id AND p.id=l.production_batch_id
              WHERE p.business_id=? AND p.production_date BETWEEN ? AND ? AND p.status='ACTIVE'
            )
            SELECT product_id,name,version,
              CASE WHEN count(qty)=count(*) THEN sum(qty) END quantity,
              CASE WHEN count(revenue)=count(*) THEN sum(revenue) END sales,
              CASE WHEN count(cost)=count(*) THEN sum(cost) END cogs,
              CASE WHEN count(revenue-cost)=count(*) THEN sum(revenue-cost) END gross
            FROM lines GROUP BY product_id,name,version ORDER BY quantity DESC NULLS LAST,name
            """,
                        businessId,
                        start,
                        end,
                        businessId,
                        start,
                        end));
        report.put(
                "batches",
                db.rows(
                        """
            SELECT p.id,l.day_entry_id,p.production_date AS day,p.product_name name,p.recipe_version version,p.batch_count jars,
             p.total_cost_paise cost,round(p.total_cost_paise/p.batch_count,2) per_jar,
             round(p.total_cost_paise::numeric/nullif(p.actual_servings,0),2) per_serving,
             p.actual_servings produced,l.actual_sold_servings sold,
             coalesce(a.servings,0) discarded,p.total_cost_paise-l.sold_servings_cost_paise-coalesce(a.amount_paise,0) remaining
            FROM dukan_khata.production_batches p LEFT JOIN dukan_khata.day_entry_production l
              ON p.business_id=l.business_id AND p.id=l.production_batch_id
            LEFT JOIN dukan_khata.financial_adjustments a
              ON a.business_id=p.business_id AND a.batch_id=p.id AND a.voided_at IS NULL
            WHERE p.business_id=? AND p.production_date BETWEEN ? AND ? AND p.status='ACTIVE'
            ORDER BY day DESC,p.id DESC
            """,
                        businessId,
                        start,
                        end));
        report.put(
                "ingredients",
                db.rows(
                        """
            SELECT day,name,unit,sum(quantity) quantity,CASE WHEN count(cost)=count(*) THEN sum(cost) END cost FROM (
            SELECT p.production_date AS day,i.ingredient_name name,i.base_unit unit,sum(i.consumed_quantity) quantity,
             CASE WHEN count(CASE WHEN i.costing_method IS NULL THEN i.consumption_cost_paise ELSE i.recipe_cost_paise END)=count(*) THEN sum(CASE WHEN i.costing_method IS NULL THEN i.consumption_cost_paise ELSE i.recipe_cost_paise END) END cost
            FROM dukan_khata.production_batch_ingredients i JOIN dukan_khata.production_batches p
             ON i.business_id=p.business_id AND i.batch_id=p.id
            WHERE p.business_id=? AND p.production_date BETWEEN ? AND ? AND p.status='ACTIVE'
            GROUP BY p.production_date,i.ingredient_name,i.base_unit
            UNION ALL
            SELECT e.business_date,i.name,m.base_unit,sum(abs(m.quantity)),sum(coalesce(m.movement_amount*100,round(abs(m.quantity)*m.unit_cost*100)))
            FROM dukan_khata.stock_movements m JOIN dukan_khata.day_entries e ON e.id=m.reference_id AND e.business_id=m.business_id
            JOIN dukan_khata.inventory_items v ON v.id=m.inventory_item_id AND v.business_id=m.business_id
            JOIN dukan_khata.ingredients i ON i.id=v.ingredient_id AND i.business_id=m.business_id
            WHERE m.reference_type='CUP_SALE' AND e.business_id=? AND e.business_date BETWEEN ? AND ? AND e.status='ACTIVE'
            GROUP BY e.business_date,i.name,m.base_unit) usage_rows GROUP BY day,name,unit ORDER BY day DESC,name
            """,
                        businessId,
                        start,
                        end,
                        businessId,
                        start,
                        end));
        report.put(
                "entries",
                db.rows(
                        """
            SELECT e.id,e.business_date AS day,e.cash_paise cash,e.upi_paise upi,e.credit_given_paise given,
              e.reported_sales_paise sales,e.cogs_paise cogs FROM dukan_khata.day_entries e
            WHERE e.business_id=? AND e.business_date BETWEEN ? AND ? AND e.status='ACTIVE'
            ORDER BY e.business_date DESC,e.id DESC
            """,
                        businessId,
                        start,
                        end));
        report.put(
                "adjustments",
                db.rows(
                        """
            SELECT a.*,e.business_date AS day FROM dukan_khata.financial_adjustments a JOIN dukan_khata.day_entries e
            ON e.business_id=a.business_id AND e.id=a.day_entry_id
            WHERE a.business_id=? AND e.business_date BETWEEN ? AND ? AND e.status='ACTIVE' AND a.voided_at IS NULL
            ORDER BY a.id DESC
            """,
                        businessId,
                        start,
                        end));
        return report;
    }
}
