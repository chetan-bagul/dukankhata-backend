package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.LedgerRequests.*;
import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.*;

import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

/** Manages expense categories, manual and linked expenses, and their payments. */
@Service
public class ExpenseLedger {
    private final LedgerSupport support;
    private final LedgerStore db;

    public ExpenseLedger(LedgerSupport support) {
        this.support = support;
        this.db = support.db;
    }

    static final String BASE =
            """
        SELECT e.*, c.name AS category_name,
          COALESCE(p.paid,0) AS paid_paise,
          e.amount_paise-COALESCE(p.paid,0) AS outstanding_paise,
          CASE WHEN COALESCE(p.paid,0)=0 THEN 'UNPAID' WHEN p.paid=e.amount_paise THEN 'PAID' ELSE 'PARTIAL' END AS payment_status
        FROM dukan_khata.expenses e JOIN dukan_khata.expense_categories c ON c.business_id=e.business_id AND c.id=e.category_id
        LEFT JOIN LATERAL (SELECT sum(amount_paise)::bigint AS paid FROM dukan_khata.expense_payments
           WHERE business_id=e.business_id AND expense_id=e.id AND status='POSTED') p ON true
        """;

    @Transactional(readOnly = true)
    public List<Map<String, Object>> categories(long businessId) {
        support.access.requireActiveBusiness(businessId);
        return db.rows(
                "SELECT * FROM dukan_khata.expense_categories WHERE business_id=? ORDER BY name",
                businessId);
    }

    @Transactional
    public Map<String, Object> category(long businessId, Category request) {
        support.lockActiveBusiness(businessId);
        require(
                db.number(
                                "SELECT count(*) FROM dukan_khata.expense_categories WHERE business_id=? AND lower(name)=lower(?)",
                                businessId,
                                request.name().trim())
                        == 0,
                "Category already exists");
        long id =
                db.insert(
                        "INSERT INTO dukan_khata.expense_categories(business_id,code,name,category_type) VALUES (?,?,?,'OPERATING_EXPENSE')",
                        businessId,
                        "CUSTOM_" + UUID.randomUUID().toString().replace("-", "").toUpperCase(),
                        request.name().trim());
        return db.one(
                "SELECT * FROM dukan_khata.expense_categories WHERE business_id=? AND id=?",
                businessId,
                id);
    }

    @Transactional
    public Map<String, Object> archive(long businessId, long id) {
        support.lockActiveBusiness(businessId);
        var category =
                db.one(
                        "SELECT * FROM dukan_khata.expense_categories WHERE business_id=? AND id=?",
                        businessId,
                        id);
        require(!booleanValue(category, "system_defined"), "System categories cannot be archived");
        db.write(
                "UPDATE dukan_khata.expense_categories SET active=false,updated_at=now() WHERE business_id=? AND id=?",
                businessId,
                id);
        return db.one(
                "SELECT * FROM dukan_khata.expense_categories WHERE business_id=? AND id=?",
                businessId,
                id);
    }

    @Transactional
    public Map<String, Object> renameCategory(long businessId, long id, Category request) {
        support.lockActiveBusiness(businessId);
        var category =
                db.one(
                        "SELECT * FROM dukan_khata.expense_categories WHERE business_id=? AND id=?",
                        businessId,
                        id);
        require(!booleanValue(category, "system_defined"), "System categories cannot be renamed");
        require(
                db.number(
                                "SELECT count(*) FROM dukan_khata.expense_categories WHERE business_id=? AND id<>? AND lower(name)=lower(?)",
                                businessId,
                                id,
                                request.name().trim())
                        == 0,
                "Category already exists");
        db.write(
                "UPDATE dukan_khata.expense_categories SET name=?,updated_at=now() WHERE business_id=? AND id=?",
                request.name().trim(),
                businessId,
                id);
        return db.one(
                "SELECT * FROM dukan_khata.expense_categories WHERE business_id=? AND id=?",
                businessId,
                id);
    }

    Map<String, Object> load(long businessId, long id) {
        var row = db.one(BASE + " WHERE e.business_id=? AND e.id=?", businessId, id);
        row.put(
                "payments",
                db.rows(
                        "SELECT * FROM dukan_khata.expense_payments WHERE business_id=? AND expense_id=? ORDER BY id DESC",
                        businessId,
                        id));
        return row;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detail(long businessId, long id) {
        support.requireOwnedBusiness(businessId);
        return load(businessId, id);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> list(
            long businessId,
            LocalDate from,
            LocalDate to,
            String source,
            Long category,
            String status,
            String payment,
            int page,
            int size) {
        return list(businessId, from, to, source, category, status, payment, null, page, size);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> list(
            long businessId,
            LocalDate from,
            LocalDate to,
            String source,
            Long category,
            String status,
            String payment,
            String categoryType,
            int page,
            int size) {
        support.requireOwnedBusiness(businessId);
        StringBuilder sql =
                new StringBuilder(
                        "SELECT * FROM (" + BASE + " WHERE e.business_id=?) e WHERE true");
        var args = new ArrayList<Object>();
        args.add(businessId);
        if (from != null) {
            sql.append(" AND expense_date>=?");
            args.add(from);
        }
        if (to != null) {
            sql.append(" AND expense_date<=?");
            args.add(to);
        }
        if (source != null) {
            sql.append(" AND source_type=?");
            args.add(source);
        }
        if (categoryType != null) {
            sql.append(" AND category_type=?");
            args.add(categoryType);
        }
        if (category != null) {
            sql.append(" AND category_id=?");
            args.add(category);
        }
        if (status != null) {
            sql.append(" AND status=?");
            args.add(status);
        }
        if ("OUTSTANDING".equals(payment)) {
            sql.append(" AND status='ACTIVE' AND payment_status IN ('UNPAID','PARTIAL')");
        } else if (payment != null) {
            sql.append(" AND payment_status=?");
            args.add(payment);
        }
        return support.page(sql + " ORDER BY expense_date DESC,id DESC", args, page, size);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(long businessId, LocalDate from, LocalDate to) {
        support.requireOwnedBusiness(businessId);
        return db.one(
                """
            SELECT COALESCE(sum(amount_paise),0) AS total_paise,
              COALESCE(sum(amount_paise) FILTER (WHERE category_type='OPERATING_EXPENSE'),0) AS operating_paise,
              COALESCE(sum(amount_paise) FILTER (WHERE category_type='INVENTORY_PURCHASE'),0) AS purchase_paise,
              COALESCE(sum(amount_paise) FILTER (WHERE category_type='UNCLASSIFIED_COST'),0) AS unclassified_paise,
              COALESCE(sum(paid_paise),0) AS paid_paise,COALESCE(sum(outstanding_paise),0) AS outstanding_paise
            FROM ("""
                        + BASE
                        + """
            WHERE e.business_id=? AND e.status='ACTIVE' AND e.expense_date BETWEEN ? AND ?) q
            """,
                businessId,
                from == null ? LocalDate.of(1900, 1, 1) : from,
                to == null ? LocalDate.of(9999, 12, 31) : to);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> cashflow(
            long businessId, LocalDate from, LocalDate to, int page, int size) {
        support.requireOwnedBusiness(businessId);
        return support.page(
                """
            SELECT p.*,e.name,e.source_type,e.category_type FROM dukan_khata.expense_payments p
            JOIN dukan_khata.expenses e ON e.business_id=p.business_id AND e.id=p.expense_id
            WHERE p.business_id=? AND p.status='POSTED' AND e.status='ACTIVE' AND p.payment_date BETWEEN ? AND ?
            ORDER BY p.payment_date DESC,p.id DESC
            """,
                List.of(
                        businessId,
                        from == null ? LocalDate.of(1900, 1, 1) : from,
                        to == null ? LocalDate.of(9999, 12, 31) : to),
                page,
                size);
    }

    @Transactional
    public Map<String, Object> create(long businessId, Expense request) {
        support.lockActiveBusiness(businessId);
        Long replay =
                support.findRecordedRequest(businessId, "EXPENSE", request.requestId(), request);
        if (replay != null) {
            return load(businessId, replay);
        }
        var category =
                db.one(
                        "SELECT * FROM dukan_khata.expense_categories WHERE business_id=? AND id=? AND active",
                        businessId,
                        request.categoryId());
        require(
                !"INVENTORY_PURCHASE".equals(textValue(category, "category_type")),
                "Use Purchase Management for inventory purchases");
        require(
                request.dueDate() == null || !request.dueDate().isBefore(request.expenseDate()),
                "Due date cannot precede expense");
        long id =
                db.insert(
                        """
            INSERT INTO dukan_khata.expenses(business_id,expense_date,name,source_type,category_id,category_type,amount_paise,due_date,notes,request_id,created_by)
            VALUES (?,?,?,'MANUAL',?,?,?,?,?,?,?)
            """,
                        businessId,
                        request.expenseDate(),
                        request.name().trim(),
                        request.categoryId(),
                        textValue(category, "category_type"),
                        request.amountPaise(),
                        request.dueDate(),
                        request.notes(),
                        request.requestId(),
                        support.currentUserId());
        if (request.initialPayment() != null) {
            addPayment(businessId, id, request.initialPayment());
        }
        support.recordCompletedRequest(businessId, "EXPENSE", request.requestId(), request, id);
        return load(businessId, id);
    }

    long purchaseExpense(long businessId, long purchase, Purchase request, long total) {
        long category =
                db.number(
                        "SELECT id FROM dukan_khata.expense_categories WHERE business_id=? AND code='INVENTORY_PURCHASE'",
                        businessId);
        long id =
                db.insert(
                        """
            INSERT INTO dukan_khata.expenses(business_id,expense_date,name,source_type,category_id,category_type,amount_paise,notes,request_id,created_by,purchase_id)
            VALUES (?,?,?,'PURCHASE',?,'INVENTORY_PURCHASE',?,?,?,?,?)
            """,
                        businessId,
                        request.purchaseDate(),
                        "Purchase #" + purchase,
                        category,
                        total,
                        request.notes(),
                        UUID.randomUUID(),
                        support.currentUserId(),
                        purchase);
        if (request.initialPayment() != null) {
            addPayment(businessId, id, request.initialPayment());
        }
        return id;
    }

    @Transactional
    public Map<String, Object> update(long businessId, long id, EditExpense request) {
        support.lockActiveBusiness(businessId);
        var payload = List.of(id, request);
        Long replay = support.findRecordedRequest(businessId, "EXPENSE_EDIT", request.requestId(), payload);
        if (replay != null) return load(businessId, replay);
        var old = load(businessId, id);
        if (request.expectedVersion() == null || request.expectedVersion() != longValue(old, "version")) {
            throw staleExpense();
        }
        require(
                "MANUAL".equals(textValue(old, "source_type"))
                        && "ACTIVE".equals(textValue(old, "status")),
                "Only active manual expenses can be edited");
        require(request.initialPayment() == null, "Record payments separately");
        require(
                request.amountPaise() >= longValue(old, "paid_paise"),
                "Amount cannot be below posted payments");
        var category =
                db.one(
                        "SELECT * FROM dukan_khata.expense_categories WHERE business_id=? AND id=? AND active",
                        businessId,
                        request.categoryId());
        require(
                !"INVENTORY_PURCHASE".equals(textValue(category, "category_type")),
                "Invalid manual category");
        require(
                request.dueDate() == null || !request.dueDate().isBefore(request.expenseDate()),
                "Invalid due date");
        int changed = db.updateCount(
                "UPDATE dukan_khata.expenses SET expense_date=?,name=?,category_id=?,category_type=?,amount_paise=?,due_date=?,notes=?,version=version+1,updated_at=now() WHERE business_id=? AND id=? AND version=?",
                request.expenseDate(),
                request.name().trim(),
                request.categoryId(),
                textValue(category, "category_type"),
                request.amountPaise(),
                request.dueDate(),
                request.notes(),
                businessId,
                id,
                request.expectedVersion());
        if (changed != 1) throw staleExpense();
        support.recordCompletedRequest(businessId, "EXPENSE_EDIT", request.requestId(), payload, id);
        return load(businessId, id);
    }

    private static DuplicateResourceException staleExpense() {
        return new DuplicateResourceException("Expense changed. Reopen the latest record before saving.");
    }

    private void bumpVersion(long businessId, long id) {
        db.write("UPDATE dukan_khata.expenses SET version=version+1, updated_at=now() WHERE business_id=? AND id=?",
                businessId, id);
    }

    private void addPayment(long businessId, long id, Payment request) {
        // Initial payments and subsequent payments share a single request namespace.
        // The enclosing business lock serializes concurrent writes.
        if (db.number("SELECT count(*) FROM dukan_khata.expense_payments WHERE business_id=? AND request_id=?",
                businessId, request.requestId()) != 0) {
            throw new DuplicateResourceException("Payment request ID already used");
        }
        money(request.amountPaise());
        var expense = load(businessId, id);
        require("ACTIVE".equals(textValue(expense, "status")), "Expense cancelled");
        require(
                request.amountPaise() <= longValue(expense, "outstanding_paise"),
                "Payment exceeds outstanding amount");
        db.insert(
                "INSERT INTO dukan_khata.expense_payments(business_id,expense_id,amount_paise,payment_method,payment_date,reference_number,notes,request_id,created_by) VALUES (?,?,?,?,?,?,?,?,?)",
                businessId,
                id,
                request.amountPaise(),
                request.paymentMethod(),
                request.paymentDate(),
                request.referenceNumber(),
                request.notes(),
                request.requestId(),
                support.currentUserId());
        support.recordCompletedRequest(businessId, "PAYMENT", request.requestId(), List.of(id, request), id);
    }

    @Transactional
    public Map<String, Object> pay(long businessId, long id, Payment request) {
        support.lockActiveBusiness(businessId);
        var payload = List.of(id, request);
        Long replay =
                support.findRecordedRequest(businessId, "PAYMENT", request.requestId(), payload);
        if (replay != null) {
            return load(businessId, replay);
        }
        addPayment(businessId, id, request);
        bumpVersion(businessId, id);
        return load(businessId, id);
    }

    @Transactional
    public Map<String, Object> voidPayment(long businessId, long id, long payment, Reason reason) {
        support.lockActiveBusiness(businessId);
        var expense = load(businessId, id);
        require("ACTIVE".equals(textValue(expense, "status")), "Expense cancelled");
        var paymentRow =
                db.one(
                        "SELECT * FROM dukan_khata.expense_payments WHERE business_id=? AND expense_id=? AND id=?",
                        businessId,
                        id,
                        payment);
        if ("POSTED".equals(textValue(paymentRow, "status"))) {
            db.write(
                    "UPDATE dukan_khata.expense_payments SET status='VOIDED',voided_at=now(),void_reason=? WHERE business_id=? AND id=?",
                    reason.reason(),
                    businessId,
                    payment);
            bumpVersion(businessId, id);
        }
        return load(businessId, id);
    }

    void cancelLinked(long businessId, long id, String reason) {
        var expense = load(businessId, id);
        require(
                longValue(expense, "paid_paise") == 0,
                "Void erroneous payments first; genuine payments require refund handling");
        db.write(
                "UPDATE dukan_khata.expenses SET status='CANCELLED',cancelled_at=now(),cancellation_reason=?,version=version+1,updated_at=now() WHERE business_id=? AND id=? AND status='ACTIVE'",
                reason,
                businessId,
                id);
    }

    @Transactional
    public Map<String, Object> cancel(long businessId, long id, Reason request) {
        support.lockActiveBusiness(businessId);
        var expense = load(businessId, id);
        require(
                "MANUAL".equals(textValue(expense, "source_type")),
                "Cancel the linked purchase instead");
        cancelLinked(businessId, id, request.reason());
        return load(businessId, id);
    }
}
