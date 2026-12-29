package com.dukanKhataBackend.demo.modules.operations;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import static com.dukanKhataBackend.demo.modules.operations.LedgerRequests.*;
import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.longValue;
import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.security.core.context.SecurityContextHolder;

@EnabledIfEnvironmentVariable(named = "RUN_PART17_INTEGRATION", matches = "true")
class Phase3LedgerIntegrationTest extends OperationsIntegrationTest {
    private final LocalDate today = LocalDate.now();

    @Test void editReplayCannotOverwriteANewerSave() {
        long category = id(expenses.category(business, new Category("Rental")));
        long key = id(expenses.create(business, new Expense(UUID.randomUUID(), category,
                "Rent", today, 10000, null, null, null)));
        var edit = new EditExpense(0L, UUID.randomUUID(), category, "Rent", today, 11000, null, null, null);
        assertEquals(1L, longValue(expenses.update(business,key,edit), "version"));
        assertEquals(1L, longValue(expenses.update(business,key,edit), "version"));
        var changed = new EditExpense(1L,edit.requestId(),category,"Rent",today,12000,null,null,null);
        assertThrows(DuplicateResourceException.class, () -> expenses.update(business,key,changed));
        var newer = new EditExpense(1L,UUID.randomUUID(),category,"Rent",today,12000,null,null,null);
        expenses.update(business,key,newer);
        var replay = expenses.update(business,key,edit);
        assertEquals(2L,longValue(replay,"version"));
        assertEquals(12000L,longValue(replay,"amount_paise"));
        var stale = new EditExpense(0L,UUID.randomUUID(),category,"Rent",today,9000,null,null,null);
        assertThrows(DuplicateResourceException.class, () -> expenses.update(business,key,stale));
    }

    @Test void initialPaymentAndStandalonePaymentShareOneIdentity() {
        var first = new Payment(UUID.randomUUID(),5000,"UPI",today,null,null);
        long purchase = id(purchases.create(business, request(20,12500,first)));
        long key = db.number("SELECT id FROM dukan_khata.expenses WHERE business_id=? AND purchase_id=?",
                business,purchase);
        var replay = expenses.pay(business,key,first);
        assertEquals(5000L,longValue(replay,"paid_paise"));
        assertEquals(7500L,longValue(replay,"outstanding_paise"));
        var conflict = new Payment(first.requestId(),6000,"UPI",today,null,null);
        assertThrows(DuplicateResourceException.class, () -> expenses.pay(business,key,conflict));
        var second = new Payment(UUID.randomUUID(),7500,"CASH",today,null,null);
        assertEquals("PAID",expenses.pay(business,key,second).get("payment_status"));
        assertEquals("PAID",expenses.pay(business,key,second).get("payment_status"));
        assertEquals(2L,db.number("SELECT count(*) FROM dukan_khata.expense_payments WHERE business_id=?",business));
        long paymentId=db.number("SELECT id FROM dukan_khata.expense_payments WHERE business_id=? AND request_id=?",
                business, second.requestId());
        expenses.voidPayment(business,key,paymentId,new Reason("Wrong method"));
        assertEquals(7500L,longValue(expenses.pay(business,key,second),"outstanding_paise"));
    }

    @Test void rejectedPaymentRollsBackEveryPurchaseWriteAndLeavesRequestReusable() {
        var invalid = request(3,1000,new Payment(UUID.randomUUID(),1001,"CASH",today,null,null));
        assertThrows(BusinessException.class, () -> purchases.create(business,invalid));
        for (String table : new String[]{"purchases","purchase_items","expenses","expense_payments",
                "inventory_items","stock_movements","operation_requests"}) {
            assertEquals(0L,db.number("SELECT count(*) FROM dukan_khata."+table+" WHERE business_id=?",business),table);
        }
        var corrected = new Purchase(invalid.requestId(),today,invalid.supplierName(),null,null,invalid.items(),null);
        long key = id(purchases.create(business,corrected));
        assertEquals(key,id(purchases.create(business,corrected)));
        assertEquals(1000L,db.number("SELECT sum(movement_amount*100) FROM dukan_khata.stock_movements WHERE business_id=?",business));
    }

    @Test void concurrentPurchaseRetryPostsOnlyOnce() throws Exception {
        var invoice = request(20,12500,null);
        var gate = new CyclicBarrier(2);
        Callable<Long> post = () -> {
            auth(owner);
            try {
                gate.await(10,TimeUnit.SECONDS);
                return id(purchases.create(business,invoice));
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<Long> a = pool.submit(post);
            Future<Long> b = pool.submit(post);
            assertEquals(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS));
        }
        assertEquals(1L,db.number("SELECT count(*) FROM dukan_khata.purchases WHERE business_id=?",business));
        assertEquals(20L,db.number("SELECT current_quantity FROM dukan_khata.inventory_items WHERE business_id=? AND product_id=?",business,product));
        assertEquals(12500L,db.number("SELECT sum(amount_paise) FROM dukan_khata.expenses WHERE business_id=?",business));
        assertEquals(1L,db.number("SELECT count(*) FROM dukan_khata.stock_movements WHERE business_id=?",business));
    }
}
