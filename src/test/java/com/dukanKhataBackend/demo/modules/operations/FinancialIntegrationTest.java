package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.CustomerCreditRequests.*;

import static org.junit.jupiter.api.Assertions.*;

import com.dukanKhataBackend.demo.common.exception.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.*;

/** Verifies sales, adjustments, and customer balances with disposable PostgreSQL and Redis. */
@EnabledIfEnvironmentVariable(named = "RUN_PART17_INTEGRATION", matches = "true")
class FinancialIntegrationTest extends OperationsIntegrationTest {
    @Autowired FinancialAdjustments adjustments;
    @Autowired FinancialReports finance;
    @Autowired DayEntryLedger days;
    @Autowired CustomerCreditLedger credit;
    final LocalDate date = LocalDate.now();

    long amount(String key) {
        var data = finance.summary(business, date, date);
        return ((Number) ((Map<?, ?>) data.get("totals")).get(key)).longValue();
    }

    void sale(long units) {
        purchases.create(business, request(20, 12500, null));
        var payload =
                new DayEntryRequests.Entry(
                        UUID.randomUUID(),
                        date,
                        0,
                        List.of(),
                        List.of(new DayEntryRequests.Sold(product, units)),
                        units * 1000,
                        0,
                        0,
                        0,
                        "sale");
        long entry = id(days.create(business, payload));
        assertEquals(entry, id(days.create(business, payload)));
        assertEquals(units * 375, amount("profit"));
        assertEquals(units * 625, amount("cogs"));
        var refund =
                new FinancialAdjustments.Adjustment(
                        UUID.randomUUID(), entry, "REFUND", "CASH", null, 0, 100, "refund");
        long refundId = id(adjustments.create(business, refund));
        assertEquals(refundId, id(adjustments.create(business, refund)));
        assertEquals(units * 375 - 100, amount("profit"));
        assertThrows(
                BusinessException.class,
                () -> days.cancel(business, entry, new LedgerRequests.Reason("test")));
        adjustments.reverse(business, refundId, new LedgerRequests.Reason("undo"));
        days.cancel(business, entry, new LedgerRequests.Reason("test"));
        assertEquals(0, amount("sales"));
        assertEquals(0, amount("profit"));
    }

    @Test
    void threeSalesReconcilePreviewHistoryProfitReplayAndReversal() {
        purchases.create(business, request(3, 1000, null));
        long[] expected = {333, 334, 333};
        long[] ids = new long[3];
        for (int i = 0; i < expected.length; i++) {
            var entry = new DayEntryRequests.Entry(UUID.randomUUID(), date, i,
                    List.of(), List.of(new DayEntryRequests.Sold(product, 1)),
                    1000, 0, 0, 0, "split cost");
            assertEquals(expected[i], LedgerSupport.longValue(days.preview(business, entry), "cogs_paise"));
            var saved = days.create(business, entry);
            ids[i] = id(saved);
            assertEquals(expected[i], LedgerSupport.longValue(saved, "cogs_paise"));
            assertEquals(ids[i], id(days.create(business, entry)));
            assertEquals(expected[i], db.number("""
                    SELECT (m.movement_amount * 100)::bigint
                    FROM dukan_khata.day_entry_sales s JOIN dukan_khata.stock_movements m
                      ON m.business_id=s.business_id AND m.id=s.stock_movement_id
                    WHERE s.business_id=? AND s.day_entry_id=? AND s.cogs_paise=?
                    """, business, ids[i], expected[i]));
        }
        assertEquals(1000, amount("cogs"));
        assertEquals(2000, amount("profit"));
        days.cancel(business, ids[2], new LedgerRequests.Reason("undo last sale"));
        assertEquals(667, amount("cogs"));
        assertEquals(1, db.number("""
                SELECT current_quantity FROM dukan_khata.inventory_items
                WHERE business_id=? AND product_id=?
                """, business, product));
    }

    @Test
    void fullSale() {
        sale(20);
    }

    @Test
    void partialSale() {
        sale(10);
    }

    @Test
    void creditAndReversal() {
        long client =
                id(
                        credit.create(
                                business,
                                new CreateCustomer(
                                        UUID.randomUUID(), "Sample", "9000000000", "", "", 0)));
        var issued = new GiveCredit(UUID.randomUUID(), date, List.of(), 50000, "advance");
        credit.give(business, client, issued);
        credit.give(business, client, issued);
        var receipt = new ReceivePayment(UUID.randomUUID(), date, 20000, "UPI", "payment");
        credit.receive(business, client, receipt);
        credit.receive(business, client, receipt);
        var snapshot = finance.summary(business, null, null);
        assertEquals(
                30000,
                ((Number) ((Map<?, ?>) snapshot.get("balances")).get("outstanding")).longValue());
        long tx =
                db.number(
                        "SELECT id FROM dukan_khata.customer_credit_transactions WHERE business_id=? AND transaction_type='CREDIT'",
                        business);
        assertThrows(
                BusinessException.class,
                () ->
                        credit.reverse(
                                business, client, tx, new LedgerRequests.Reason("bad correction")));
        credit.receive(
                business,
                client,
                new ReceivePayment(UUID.randomUUID(), date, 30000, "CASH", "settle"));
        assertEquals(0, amount("sales"));
        assertEquals(50000, amount("collections"));
        auth(owner());
        assertThrows(ResourceNotFoundException.class, () -> finance.summary(business, null, null));
    }
}
