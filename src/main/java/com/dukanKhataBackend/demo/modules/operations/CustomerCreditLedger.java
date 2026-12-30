package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.CustomerCreditRequests.*;
import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.*;

import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Records customer credit and payments. Day Entry posts the corresponding sales and stock movements. */
@Service
public class CustomerCreditLedger {
    private static final LocalDate FIRST = LocalDate.of(1900, 1, 1);
    private final LedgerSupport support;
    private final LedgerStore db;

    public CustomerCreditLedger(LedgerSupport support) {
        this.support = support;
        this.db = support.db;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private void date(LocalDate d) {
        require(
                d != null
                        && !d.isBefore(FIRST)
                        && !d.isAfter(LocalDate.now(ZoneId.of("Asia/Kolkata"))),
                "Choose today or a past date");
    }

    private Map<String, Object> customer(long businessId, long id) {
        return db.one(
                "SELECT * FROM dukan_khata.credit_customers WHERE business_id=? AND id=?",
                businessId,
                id);
    }

    private long balance(long businessId, long id) {
        return db.number(
                """
            SELECT c.opening_balance_paise + COALESCE(sum(CASE WHEN t.transaction_type='CREDIT' THEN t.amount_paise ELSE -t.amount_paise END),0)
            FROM dukan_khata.credit_customers c LEFT JOIN dukan_khata.customer_credit_transactions t
              ON t.business_id=c.business_id AND t.customer_id=c.id AND t.reversed_at IS NULL
            WHERE c.business_id=? AND c.id=? GROUP BY c.id,c.opening_balance_paise
            """,
                businessId,
                id);
    }

    private void active(Map<String, Object> customer) {
        require(booleanValue(customer, "active"), "Restore the archived customer first");
    }

    // One batched read for each table. No other business's rows can be joined.
    private List<Map<String, Object>> load(long businessId, Long id) {
        var list =
                id == null
                        ? db.rows(
                                "SELECT * FROM dukan_khata.credit_customers WHERE business_id=? ORDER BY name,id",
                                businessId)
                        : db.rows(
                                "SELECT * FROM dukan_khata.credit_customers WHERE business_id=? AND id=?",
                                businessId,
                                id);
        Map<Long, List<Map<String, Object>>> txByCustomer = new HashMap<>(),
                itemsByTransaction = new HashMap<>();
        var transactions =
                id == null
                        ? db.rows(
                                "SELECT * FROM dukan_khata.customer_credit_transactions WHERE reversed_at IS NULL AND business_id=? ORDER BY transaction_date,id",
                                businessId)
                        : db.rows(
                                "SELECT * FROM dukan_khata.customer_credit_transactions WHERE reversed_at IS NULL AND business_id=? AND customer_id=? ORDER BY transaction_date,id",
                                businessId,
                                id);
        var items =
                id == null
                        ? db.rows(
                                "SELECT * FROM dukan_khata.customer_credit_items WHERE business_id=? ORDER BY id",
                                businessId)
                        : db.rows(
                                """
                SELECT i.* FROM dukan_khata.customer_credit_items i
                JOIN dukan_khata.customer_credit_transactions t ON t.business_id=i.business_id AND t.id=i.transaction_id
                WHERE i.business_id=? AND t.customer_id=? ORDER BY i.id
                """,
                                businessId,
                                id);
        for (var item : items) {
            itemsByTransaction
                    .computeIfAbsent(longValue(item, "transaction_id"), k -> new ArrayList<>())
                    .add(item);
        }
        for (var transaction : transactions) {
            transaction.put(
                    "items",
                    itemsByTransaction.getOrDefault(longValue(transaction, "id"), List.of()));
            txByCustomer
                    .computeIfAbsent(longValue(transaction, "customer_id"), k -> new ArrayList<>())
                    .add(transaction);
        }
        for (var customer : list) {
            customer.put(
                    "transactions",
                    txByCustomer.getOrDefault(longValue(customer, "id"), List.of()));
        }
        return list;
    }

    private Map<String, Object> loadOne(long businessId, long id) {
        customer(businessId, id);
        return load(businessId, id).getFirst();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(long businessId) {
        support.requireOwnedBusiness(businessId);
        return load(businessId, null);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(long businessId, long id) {
        support.requireOwnedBusiness(businessId);
        return loadOne(businessId, id);
    }

    private void uniquePhone(long businessId, long id, String phone) {
        if (db.number(
                        "SELECT count(*) FROM dukan_khata.credit_customers WHERE business_id=? AND phone=? AND id<>?",
                        businessId,
                        phone,
                        id)
                > 0) {
            throw new DuplicateResourceException("This mobile number is already registered.");
        }
    }

    @Transactional
    public Map<String, Object> create(long businessId, CreateCustomer request) {
        support.lockActiveBusiness(businessId);
        Long replay =
                support.findRecordedRequest(
                        businessId, "CUSTOMER_CREATE", request.requestId(), request);
        if (replay != null) {
            return loadOne(businessId, replay);
        }
        uniquePhone(businessId, 0, request.phone());
        long id =
                db.insert(
                        """
            INSERT INTO dukan_khata.credit_customers(business_id,name,phone,address,notes,opening_balance_paise,created_by)
            VALUES (?,?,?,?,?,?,?)
            """,
                        businessId,
                        request.name().trim(),
                        request.phone(),
                        trim(request.address()),
                        trim(request.notes()),
                        request.openingBalancePaise(),
                        support.currentUserId());
        support.recordCompletedRequest(
                businessId, "CUSTOMER_CREATE", request.requestId(), request, id);
        return loadOne(businessId, id);
    }

    @Transactional
    public Map<String, Object> edit(long businessId, long id, EditCustomer request) {
        support.lockActiveBusiness(businessId);
        active(customer(businessId, id));
        uniquePhone(businessId, id, request.phone());
        db.write(
                "UPDATE dukan_khata.credit_customers SET name=?,phone=?,address=?,notes=?,updated_at=now() WHERE business_id=? AND id=?",
                request.name().trim(),
                request.phone(),
                trim(request.address()),
                trim(request.notes()),
                businessId,
                id);
        return loadOne(businessId, id);
    }

    @Transactional
    public Map<String, Object> setActive(long businessId, long id, boolean value) {
        support.lockActiveBusiness(businessId);
        customer(businessId, id);
        require(
                value || balance(businessId, id) == 0,
                "Settle the outstanding balance before archiving");
        db.write(
                "UPDATE dukan_khata.credit_customers SET active=?,updated_at=now() WHERE business_id=? AND id=?",
                value,
                businessId,
                id);
        return loadOne(businessId, id);
    }

    private boolean legacyDay(long businessId, LocalDate d) {
        return db.number(
                        """
            SELECT count(*) FROM dukan_khata.day_entries WHERE business_id=? AND business_date=? AND status='ACTIVE'
              AND NOT credit_ledger_linked AND (credit_given_paise>0 OR credit_received_paise>0)
            """,
                        businessId,
                        d)
                > 0;
    }

    private void checkDate(long businessId, LocalDate d) {
        date(d);
        require(
                !legacyDay(businessId, d),
                "This date already has manual credit totals. Use a new date or reconcile the old day first.");
    }

    private long insert(
            long businessId,
            long customer,
            LocalDate date,
            String type,
            long amount,
            long products,
            long cash,
            String method,
            String notes,
            UUID requestId) {
        return db.insert(
                """
            INSERT INTO dukan_khata.customer_credit_transactions(business_id,customer_id,transaction_date,transaction_type,amount_paise,product_credit_paise,cash_advance_paise,payment_method,notes,request_id,created_by)
            VALUES (?,?,?,?,?,?,?,?,?,?,?)
            """,
                businessId,
                customer,
                date,
                type,
                amount,
                products,
                cash,
                method,
                trim(notes),
                requestId,
                support.currentUserId());
    }

    @Transactional
    public Map<String, Object> give(long businessId, long id, GiveCredit request) {
        support.lockActiveBusiness(businessId);
        customer(businessId, id);
        var payload = List.of(id, request);
        Long replay =
                support.findRecordedRequest(
                        businessId, "CUSTOMER_CREDIT", request.requestId(), payload);
        if (replay != null) {
            return loadOne(businessId, id);
        }
        active(customer(businessId, id));
        checkDate(businessId, request.date());
        record Priced(long id, String name, long quantity, long price, long total) {}
        List<Priced> lines = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        long productTotal = 0;
        for (var item : request.items()) {
            require(seen.add(item.productId()), "Combine duplicate products into one line");
            var product =
                    db.one(
                            "SELECT id,name,selling_price FROM dukan_khata.products WHERE business_id=? AND id=? AND active",
                            businessId,
                            item.productId());
            long price = money(paise(decimalValue(product, "selling_price")));
            if (price != item.expectedUnitPricePaise()) {
                throw new DuplicateResourceException(
                        "Product price changed. Refresh and review your entry.");
            }
            long subtotal;
            try {
                subtotal = money(Math.multiplyExact(price, item.quantity()));
            } catch (ArithmeticException e) {
                throw invalid("Amount out of range");
            }
            productTotal = DayEntryLedger.add(productTotal, subtotal);
            lines.add(
                    new Priced(
                            item.productId(),
                            textValue(product, "name"),
                            item.quantity(),
                            price,
                            subtotal));
        }
        long amount = money(DayEntryLedger.add(productTotal, request.cashAdvancePaise()));
        DayEntryLedger.add(balance(businessId, id), amount);
        long transactionId =
                insert(
                        businessId,
                        id,
                        request.date(),
                        "CREDIT",
                        amount,
                        productTotal,
                        request.cashAdvancePaise(),
                        "CREDIT",
                        request.notes(),
                        request.requestId());
        for (var line : lines) {
            db.write(
                    """
            INSERT INTO dukan_khata.customer_credit_items(business_id,transaction_id,product_id,product_name,quantity,unit_price_paise,line_total_paise)
            VALUES (?,?,?,?,?,?,?)
            """,
                    businessId,
                    transactionId,
                    line.id(),
                    line.name(),
                    line.quantity(),
                    line.price(),
                    line.total());
        }
        support.recordCompletedRequest(
                businessId, "CUSTOMER_CREDIT", request.requestId(), payload, transactionId);
        return loadOne(businessId, id);
    }

    @Transactional
    public Map<String, Object> receive(long businessId, long id, ReceivePayment request) {
        support.lockActiveBusiness(businessId);
        customer(businessId, id);
        var payload = List.of(id, request);
        Long replay =
                support.findRecordedRequest(
                        businessId, "CUSTOMER_PAYMENT", request.requestId(), payload);
        if (replay != null) {
            return loadOne(businessId, id);
        }
        active(customer(businessId, id));
        checkDate(businessId, request.date());
        require(
                request.amountPaise() <= balance(businessId, id),
                "Payment cannot exceed the outstanding balance.");
        // A backdated payment may not make any historical running balance negative.
        long available =
                db.number(
                        """
            SELECT c.opening_balance_paise+COALESCE(sum(CASE WHEN t.transaction_type='CREDIT' THEN t.amount_paise ELSE -t.amount_paise END),0)
            FROM dukan_khata.credit_customers c LEFT JOIN dukan_khata.customer_credit_transactions t
              ON t.business_id=c.business_id AND t.customer_id=c.id AND t.reversed_at IS NULL AND t.transaction_date<=?
            WHERE c.business_id=? AND c.id=? GROUP BY c.id,c.opening_balance_paise
            """,
                        request.date(),
                        businessId,
                        id);
        require(
                request.amountPaise() <= available,
                "Payment exceeds the balance on the selected date");
        long running = available - request.amountPaise();
        for (var row :
                db.rows(
                        """
            SELECT transaction_type,amount_paise FROM dukan_khata.customer_credit_transactions
            WHERE reversed_at IS NULL AND business_id=? AND customer_id=? AND transaction_date>? ORDER BY transaction_date,id
            """,
                        businessId,
                        id,
                        request.date())) {
            running =
                    Math.addExact(
                            running,
                            "CREDIT".equals(textValue(row, "transaction_type"))
                                    ? longValue(row, "amount_paise")
                                    : -longValue(row, "amount_paise"));
            require(running >= 0, "Payment would make a later balance negative");
        }
        long transactionId =
                insert(
                        businessId,
                        id,
                        request.date(),
                        "PAYMENT",
                        request.amountPaise(),
                        0,
                        0,
                        request.paymentMethod(),
                        request.notes(),
                        request.requestId());
        support.recordCompletedRequest(
                businessId, "CUSTOMER_PAYMENT", request.requestId(), payload, transactionId);
        return loadOne(businessId, id);
    }

    // The preview token identifies the set of pending transactions. The business lock
    // keeps that set consistent while a day entry is being saved.
    record Pending(
            List<Long> ids,
            long sales,
            long advances,
            long cash,
            long upi,
            long bank,
            Map<Long, Long> quantities,
            String token) {
        long received() {
            return DayEntryLedger.add(DayEntryLedger.add(cash, upi), bank);
        }

        Map<String, Object> view() {
            var out = new LinkedHashMap<String, Object>();
            out.put("token", token);
            out.put("transaction_count", ids.size());
            out.put("credit_given_paise", sales);
            out.put("cash_advance_paise", advances);
            out.put("credit_received_paise", received());
            out.put("credit_received_cash_paise", cash);
            out.put("credit_received_upi_paise", upi);
            out.put("credit_received_bank_paise", bank);
            out.put(
                    "products",
                    quantities.entrySet().stream()
                            .map(e -> Map.of("product_id", e.getKey(), "quantity", e.getValue()))
                            .toList());
            return out;
        }
    }

    private String token(long businessId, LocalDate date, List<Long> ids) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(
                                            (businessId + ":" + date + ":" + ids)
                                                    .getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    Pending pending(long businessId, LocalDate date) {
        return transactions(businessId, date, null);
    }

    Pending transactions(long businessId, LocalDate date, Long entryId) {
        var rows =
                db.rows(
                        """
            SELECT t.*,i.product_id,i.quantity FROM dukan_khata.customer_credit_transactions t
            LEFT JOIN dukan_khata.customer_credit_items i ON i.business_id=t.business_id AND i.transaction_id=t.id
            WHERE t.reversed_at IS NULL AND t.business_id=? AND t.transaction_date=? AND t.day_entry_id IS NOT DISTINCT FROM CAST(? AS bigint) ORDER BY t.id,i.id
            """,
                        businessId,
                        date,
                        entryId);
        List<Long> ids = new ArrayList<>();
        Map<Long, Long> quantities = new LinkedHashMap<>();
        long sales = 0, advances = 0, cash = 0, upi = 0, bank = 0, last = -1;
        for (var row : rows) {
            long id = longValue(row, "id");
            if (id != last) {
                last = id;
                ids.add(id);
                sales = DayEntryLedger.add(sales, longValue(row, "product_credit_paise"));
                advances = DayEntryLedger.add(advances, longValue(row, "cash_advance_paise"));
                if ("PAYMENT".equals(textValue(row, "transaction_type"))) {
                    switch (textValue(row, "payment_method")) {
                        case "CASH" ->
                                cash = DayEntryLedger.add(cash, longValue(row, "amount_paise"));
                        case "UPI" -> upi = DayEntryLedger.add(upi, longValue(row, "amount_paise"));
                        case "BANK_TRANSFER" ->
                                bank = DayEntryLedger.add(bank, longValue(row, "amount_paise"));
                        default -> throw new IllegalStateException("Invalid payment method");
                    }
                }
            }
            if (row.get("product_id") != null) {
                quantities.merge(
                        longValue(row, "product_id"), longValue(row, "quantity"), Math::addExact);
            }
        }
        return new Pending(
                List.copyOf(ids),
                sales,
                advances,
                cash,
                upi,
                bank,
                quantities,
                token(businessId, date, ids));
    }

    Map<String, Object> dailyView(long businessId, LocalDate date) {
        var result = pending(businessId, date).view();
        result.put("manual_credit_conflict", legacyDay(businessId, date));
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> daily(long businessId, LocalDate d) {
        support.requireOwnedBusiness(businessId);
        require(d != null, "Choose the business date.");
        return dailyView(businessId, d);
    }

    Pending verify(long businessId, DayEntryRequests.Entry request) {
        Pending product = pending(businessId, request.businessDate());
        if (request.creditLedgerToken() == null) {
            require(
                    db.number(
                                    "SELECT count(*) FROM dukan_khata.customer_credit_transactions WHERE reversed_at IS NULL AND business_id=? AND transaction_date=?",
                                    businessId,
                                    request.businessDate())
                            == 0,
                    "Use the updated Day Entry to include customer credit automatically");
            return null; // original manual API, only on dates with no customer ledger.
        }
        if (!product.token().equals(request.creditLedgerToken())
                || product.sales() != request.creditGivenPaise()
                || product.received() != request.creditReceivedPaise()) {
            throw new DuplicateResourceException(
                    "Customer credit changed. Refresh Day Entry before saving.");
        }
        require(
                product.ids().isEmpty() || !legacyDay(businessId, request.businessDate()),
                "This date already has manual credit totals. Use a new date or reconcile the old day first.");
        return product;
    }

    void link(long businessId, LocalDate date, long entry, Pending product) {
        if (product == null || product.ids().isEmpty()) {
            return;
        }
        db.write(
                "UPDATE dukan_khata.customer_credit_transactions SET day_entry_id=? WHERE business_id=? AND transaction_date=? AND day_entry_id IS NULL AND reversed_at IS NULL",
                entry,
                businessId,
                date);
    }

    void unlink(long businessId, long entry) {
        db.write(
                "UPDATE dukan_khata.customer_credit_transactions SET day_entry_id=NULL WHERE business_id=? AND day_entry_id=?",
                businessId,
                entry);
    }

    /** Reverse only unposted rows. Posted rows must first be unlinked by safe day cancellation. */
    @Transactional
    public Map<String, Object> reverse(
            long businessId, long id, long transactionId, LedgerRequests.Reason input) {
        support.lockActiveBusiness(businessId);
        active(customer(businessId, id));
        var row =
                db.one(
                        """
            SELECT * FROM dukan_khata.customer_credit_transactions
            WHERE business_id=? AND customer_id=? AND id=? FOR UPDATE
            """,
                        businessId,
                        id,
                        transactionId);
        if (row.get("reversed_at") != null) {
            return loadOne(businessId, id);
        }
        require(row.get("day_entry_id") == null, "Cancel the linked Day Entry first.");
        db.write(
                """
            UPDATE dukan_khata.customer_credit_transactions
            SET reversed_at=now(),reversed_by=?,reversal_reason=?
            WHERE business_id=? AND customer_id=? AND id=?
            """,
                support.currentUserId(),
                input.reason().trim(),
                businessId,
                id,
                transactionId);
        // A positive final balance alone is insufficient for a backdated correction.
        require(
                db.number(
                                """
            SELECT count(*) FROM (
              SELECT c.opening_balance_paise + sum(CASE WHEN t.transaction_type='CREDIT'
                  THEN t.amount_paise ELSE -t.amount_paise END)
                  OVER (ORDER BY transaction_date,t.id) AS balance
              FROM dukan_khata.customer_credit_transactions t
              JOIN dukan_khata.credit_customers c ON c.business_id=t.business_id AND c.id=t.customer_id
              WHERE t.business_id=? AND t.customer_id=? AND t.reversed_at IS NULL
            ) history WHERE balance<0
            """,
                                businessId,
                                id)
                        == 0,
                "Reverse dependent payments first.");
        return loadOne(businessId, id);
    }

    // A correction must never pick up newly entered credit for the same date.
    void relink(long businessId, long replacement, Pending original) {
        for (long transaction : original.ids()) {
            db.write(
                    """
                UPDATE dukan_khata.customer_credit_transactions SET day_entry_id=?
                WHERE business_id=? AND id=? AND reversed_at IS NULL AND day_entry_id IS NULL
                """,
                    replacement,
                    businessId,
                    transaction);
        }
    }
}
