package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class BusinessReads {
    private final LedgerSupport support;
    private final LedgerStore db;

    public BusinessReads(LedgerSupport support) {
        this.support = support;
        this.db = support.db;
    }

    public record Customer(long id, String name, boolean active, BigDecimal balancePaise) {}
    public record Transaction(long id, LocalDate transactionDate, String transactionType,
                              long amountPaise, String paymentMethod) {}
    public record Dashboard(LocalDate from, LocalDate to, BigDecimal salesPaise, BigDecimal costPaise,
                            BigDecimal operatingPaise, BigDecimal lossPaise, BigDecimal profitPaise,
                            BigDecimal collectionsPaise, boolean usesEstimates) {}

    public ReadWindow.Page<Customer> customers(long businessId, Long before, int size) {
        support.requireOwnedBusiness(businessId);
        ReadWindow.validate(before, size);
        var rows = db.rows("""
            SELECT c.id,c.name,c.active,c.opening_balance_paise + coalesce(b.net,0) balance
            FROM (SELECT business_id,id,name,active,opening_balance_paise
                  FROM dukan_khata.credit_customers WHERE business_id=? AND id < ?
                  ORDER BY id DESC LIMIT ?) c
            LEFT JOIN LATERAL (
                SELECT sum(CASE WHEN transaction_type='CREDIT' THEN amount_paise ELSE -amount_paise END) net
                FROM dukan_khata.customer_credit_transactions t
                WHERE t.business_id=c.business_id AND t.customer_id=c.id AND t.reversed_at IS NULL
            ) b ON true ORDER BY c.id DESC
            """, businessId, before == null ? Long.MAX_VALUE : before, size+1);
        return ReadWindow.page(rows.stream().map(row -> new Customer(longValue(row,"id"),
                textValue(row,"name"),booleanValue(row,"active"),decimalValue(row,"balance"))).toList(),
                size, Customer::id);
    }

    public ReadWindow.Page<Transaction> history(long businessId, long customerId, Long before, int size) {
        support.requireOwnedBusiness(businessId);
        ReadWindow.validate(before, size);
        db.one("SELECT id FROM dukan_khata.credit_customers WHERE business_id=? AND id=?", businessId, customerId);
        var rows = db.rows("""
            SELECT id,transaction_date,transaction_type,amount_paise,payment_method
            FROM dukan_khata.customer_credit_transactions
            WHERE business_id=? AND customer_id=? AND reversed_at IS NULL AND id < ?
            ORDER BY id DESC LIMIT ?
            """, businessId, customerId, before == null ? Long.MAX_VALUE : before, size+1);
        return ReadWindow.page(rows.stream().map(row -> new Transaction(longValue(row,"id"),
                LocalDate.parse(row.get("transaction_date").toString()), textValue(row,"transaction_type"),
                longValue(row,"amount_paise"),textValue(row,"payment_method"))).toList(),size,Transaction::id);
    }

    public Dashboard dashboard(long businessId, LocalDate from, LocalDate to) {
        support.requireOwnedBusiness(businessId);
        var range = ReadWindow.dates(from,to,LocalDate.now(ZoneId.of("Asia/Kolkata")));
        var totals = FinancialMath.total(db.rows("""
            SELECT sales,estimate,cogs,operating,loss,unclassified,collections
            FROM dukan_khata.financial_days WHERE business_id=? AND day BETWEEN ? AND ?
            """, businessId,range.from(),range.to()));
        boolean estimates = db.number("""
            SELECT CASE WHEN EXISTS (
              SELECT 1 FROM dukan_khata.day_entries e JOIN dukan_khata.day_entry_sales s
              ON s.business_id=e.business_id AND s.day_entry_id=e.id
              WHERE e.business_id=? AND e.business_date BETWEEN ? AND ? AND e.status='ACTIVE'
              AND s.cost_method='ESTIMATED_COST') THEN 1 ELSE 0 END
            """,businessId,range.from(),range.to()) == 1;
        return new Dashboard(range.from(),range.to(),decimalValue(totals,"sales"),decimalValue(totals,"cogs"),
                decimalValue(totals,"operating"),decimalValue(totals,"loss"),decimalValue(totals,"profit"),
                decimalValue(totals,"collections"),estimates);
    }
}
