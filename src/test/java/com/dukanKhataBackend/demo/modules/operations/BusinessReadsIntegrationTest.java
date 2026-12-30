package com.dukanKhataBackend.demo.modules.operations;

import static org.junit.jupiter.api.Assertions.*;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

@EnabledIfEnvironmentVariable(named = "RUN_PART17_INTEGRATION", matches = "true")
class BusinessReadsIntegrationTest extends OperationsIntegrationTest {
    @Autowired BusinessReads reads;
    @Autowired CustomerCreditLedger credit;
    @Autowired DayEntryLedger days;
    @Autowired FinancialReports reports;
    private final LocalDate date = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    @Test void creditCursorAndOwnerBoundary() {
        long first = id(credit.create(business, new CustomerCreditRequests.CreateCustomer(
                UUID.randomUUID(),"One","9000000001","","",0)));
        long second = id(credit.create(business, new CustomerCreditRequests.CreateCustomer(
                UUID.randomUUID(),"Two","9000000002","","",2500)));
        credit.receive(business,second,new CustomerCreditRequests.ReceivePayment(
                UUID.randomUUID(),date,500,"UPI","test"));
        var page = reads.customers(business,null,1);
        assertTrue(page.hasMore());
        assertEquals(second,page.content().getFirst().id());
        assertEquals(0,BigDecimal.valueOf(2000).compareTo(page.content().getFirst().balancePaise()));
        var next = reads.customers(business,page.nextCursor(),1);
        assertEquals(first,next.content().getFirst().id());
        assertNull(next.nextCursor());
        assertEquals(500L,reads.history(business,second,null,10).content().getFirst().amountPaise());
        auth(owner());
        assertThrows(ResourceNotFoundException.class,()->reads.customers(business,null,1));
        assertThrows(ResourceNotFoundException.class,()->reads.history(business,second,null,1));
        assertThrows(ResourceNotFoundException.class,()->reads.dashboard(business,null,null));
    }

    @Test void customerSummaryStaysBoundedWithALargerShop() {
        db.write("""
                INSERT INTO dukan_khata.credit_customers(business_id,name,phone,created_by)
                SELECT ?, 'Fixture '||n, lpad(n::text,10,'0'), ?
                FROM generate_series(1,1000) n
                """, business,owner);
        reads.customers(business,null,20);
        long[] elapsed = new long[20];
        Long before = null;
        for (int n=0;n<elapsed.length;n++) {
            long started=System.nanoTime();
            var page=reads.customers(business,before,20);
            elapsed[n]=(System.nanoTime()-started)/1000;
            assertEquals(20,page.content().size());
            assertTrue(page.hasMore());
            if (before!=null) assertTrue(page.content().getFirst().id()<before);
            before=page.nextCursor();
        }
        java.util.Arrays.sort(elapsed);
        System.out.printf("Customer pages (20 sequential reads, microseconds) p50=%d p95=%d%n",
                elapsed[9],elapsed[18]);
    }

    @Test void allRevisionsReachableAndTotalsAgree() {
        db.write("""
            INSERT INTO dukan_khata.day_entries
            (business_id,business_date,revision,request_id,cash_paise,upi_paise,credit_given_paise,
             credit_received_paise,created_by,quantity_sales_revenue_paise,known_cogs_paise,cogs_paise)
            SELECT ?,?,n,gen_random_uuid(),100,0,0,0,?,100,40,40 FROM generate_series(1,101) n
            """,business,date,owner);
        var first=days.day(business,date,null);
        assertEquals(true,first.get("has_more"));
        assertEquals(100,((java.util.List<?>)first.get("entries")).size());
        var last=days.day(business,date,(Long)first.get("next_before_revision"));
        assertEquals(false,last.get("has_more"));
        assertEquals(1,((java.util.List<?>)last.get("entries")).size());
        var summary=reads.dashboard(business,date,date);
        assertEquals(0,BigDecimal.valueOf(6060).compareTo(summary.profitPaise()));
        var totals=(java.util.Map<?,?>)reports.summary(business,date,date).get("totals");
        assertEquals(0,summary.profitPaise().compareTo((BigDecimal)totals.get("profit")));
    }
}
