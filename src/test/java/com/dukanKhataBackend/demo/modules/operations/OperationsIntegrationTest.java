package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.LedgerRequests.*;

import static org.junit.jupiter.api.Assertions.*;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.security.SessionPrincipal;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Disposable PostgreSQL/Redis only; opt-in using RUN_PART17_INTEGRATION=true. */
@EnabledIfEnvironmentVariable(named = "RUN_PART17_INTEGRATION", matches = "true")
@org.springframework.test.context.TestPropertySource(locations="classpath:isolated.properties")
@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:postgresql://127.0.0.1:15432/postgres",
            "spring.datasource.username=postgres",
            "spring.datasource.password=",
            "spring.data.redis.host=127.0.0.1",
            "spring.data.redis.port=16379",
            "spring.data.redis.password=",
            "spring.data.redis.ssl.enabled=false"
        })
class OperationsIntegrationTest {
    @Autowired LedgerStore db;
    @Autowired ExpenseLedger expenses;
    @Autowired PurchaseLedger purchases;
    @Autowired ProductionLedger production;
    long owner, business, product;

    long id(Map<String, Object> row) {
        return ((Number) row.get("id")).longValue();
    }

    void auth(long id) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(
                                new SessionPrincipal(id, "fixture@example.test"), null, List.of()));
    }

    long owner() {
        return db.insert(
                "INSERT INTO dukan_khata.users(name,email,password_hash) VALUES (?,?,?)",
                "Fixture",
                UUID.randomUUID() + "@example.test",
                "disabled");
    }

    @BeforeEach
    void setup() {
        owner = owner();
        auth(owner);
        business =
                db.insert(
                        "INSERT INTO dukan_khata.businesses(owner_id,name,business_type) VALUES (?,?,?)",
                        owner,
                        "Fixture",
                        "Retail");
        product =
                db.insert(
                        "INSERT INTO dukan_khata.products(business_id,name,tracking_type,selling_unit,selling_price) VALUES (?,?,'QUANTITY_BASED','piece',10)",
                        business,
                        "Bottle");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    Purchase request(int quantity, long total, Payment payment) {
        return new Purchase(
                UUID.randomUUID(),
                LocalDate.now(),
                "Supplier",
                null,
                null,
                List.of(
                        new PurchaseLine(
                                "PRODUCT",
                                product,
                                BigDecimal.valueOf(quantity),
                                "PIECE",
                                null,
                                total)),
                payment);
    }

    @Test
    void purchaseIdempotencyCostPaymentsRollbackAndIsolation() {
        var first =
                request(
                        20,
                        12500,
                        new Payment(UUID.randomUUID(), 5000, "CASH", LocalDate.now(), null, null));
        var saved = purchases.create(business, first);
        assertEquals(id(saved), id(purchases.create(business, first)));
        purchases.create(business, request(30, 21000, null));
        var stock =
                db.one(
                        "SELECT * FROM dukan_khata.inventory_items WHERE business_id=? AND product_id=?",
                        business,
                        product);
        assertEquals(0, new BigDecimal("50").compareTo((BigDecimal) stock.get("current_quantity")));
        assertEquals(
                0, new BigDecimal("6.70").compareTo((BigDecimal) stock.get("average_unit_cost")));
        assertEquals(
                2,
                db.number(
                        "SELECT count(*) FROM dukan_khata.expenses WHERE business_id=? AND source_type='PURCHASE'",
                        business));
        assertThrows(
                BusinessException.class,
                () ->
                        purchases.create(
                                business,
                                request(
                                        1,
                                        100,
                                        new Payment(
                                                UUID.randomUUID(),
                                                101,
                                                "UPI",
                                                LocalDate.now(),
                                                null,
                                                null))));
        assertEquals(
                2,
                db.number(
                        "SELECT count(*) FROM dukan_khata.purchases WHERE business_id=?",
                        business));
        assertEquals(
                2,
                db.number(
                        "SELECT count(*) FROM dukan_khata.stock_movements WHERE business_id=?",
                        business));
        auth(owner());
        assertThrows(ResourceNotFoundException.class, () -> purchases.detail(business, id(saved)));
    }

    @Test
    void manualExpensePaymentAndCancellation() {
        long category = id(expenses.category(business, new Category("Rent fixture")));
        var r =
                new Expense(
                        UUID.randomUUID(),
                        category,
                        "Rent",
                        LocalDate.now(),
                        10000,
                        null,
                        null,
                        null);
        long expense = id(expenses.create(business, r));
        assertEquals(expense, id(expenses.create(business, r)));
        var payment = new Payment(UUID.randomUUID(), 2500, "UPI", LocalDate.now(), null, null);
        var paid = expenses.pay(business, expense, payment);
        assertEquals("PARTIAL", paid.get("payment_status"));
        expenses.pay(business, expense, payment);
        assertEquals(
                1,
                db.number(
                        "SELECT count(*) FROM dukan_khata.expense_payments WHERE expense_id=?",
                        expense));
        assertThrows(
                BusinessException.class,
                () -> expenses.cancel(business, expense, new Reason("Mistake")));
        long paymentId =
                db.number(
                        "SELECT id FROM dukan_khata.expense_payments WHERE expense_id=?", expense);
        expenses.voidPayment(business, expense, paymentId, new Reason("Mistaken entry"));
        assertEquals(
                "CANCELLED",
                expenses.cancel(business, expense, new Reason("Mistake")).get("status"));
    }
}
