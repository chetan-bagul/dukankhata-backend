package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.LedgerSupport.*;

import jakarta.validation.constraints.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Records and reverses refunds, discounts, and the cost of discarded servings. */
@Service
public class FinancialAdjustments {
    public record Adjustment(
            @NotNull UUID requestId,
            @Positive long dayEntryId,
            @NotNull @Pattern(regexp = "REFUND|DISCOUNT|WASTE") String kind,
            @NotNull @Pattern(regexp = "CASH|UPI|NONE") String method,
            @Positive Long batchId,
            @PositiveOrZero long servings,
            @PositiveOrZero long amountPaise,
            @NotBlank @Size(max = 500) String reason) {}

    private final LedgerSupport support;
    private final LedgerStore db;

    public FinancialAdjustments(LedgerSupport support) {
        this.support = support;
        this.db = support.db;
    }

    private Map<String, Object> load(long businessId, long id) {
        return db.one(
                "SELECT * FROM dukan_khata.financial_adjustments WHERE business_id=? AND id=?",
                businessId,
                id);
    }

    @Transactional
    public Map<String, Object> create(long businessId, Adjustment request) {
        support.lockActiveBusiness(businessId);
        var replay =
                support.findRecordedRequest(businessId, "FINANCE", request.requestId(), request);
        if (replay != null) {
            return load(businessId, replay);
        }
        var entry =
                db.one(
                        "SELECT * FROM dukan_khata.day_entries WHERE business_id=? AND id=? AND status='ACTIVE'",
                        businessId,
                        request.dayEntryId());
        long amount = request.amountPaise();
        if ("WASTE".equals(request.kind())) {
            require(
                    request.batchId() != null
                            && request.servings() > 0
                            && amount == 0
                            && "NONE".equals(request.method()),
                    "Choose a batch and discarded servings.");
            var row =
                    db.one(
                            """
                SELECT p.actual_servings,p.total_cost_paise,l.actual_sold_servings,l.sold_servings_cost_paise
                FROM dukan_khata.production_batches p JOIN dukan_khata.day_entry_production l
                ON p.business_id=l.business_id AND p.id=l.production_batch_id
                WHERE p.business_id=? AND l.day_entry_id=? AND p.id=? AND p.status='ACTIVE'
                """,
                            businessId,
                            request.dayEntryId(),
                            request.batchId());
            require(
                    row.get("total_cost_paise") != null
                            && row.get("actual_servings") != null
                            && row.get("sold_servings_cost_paise") != null,
                    "Missing production cost or servings.");
            long unsold =
                    longValue(row, "actual_servings") - longValue(row, "actual_sold_servings");
            require(request.servings() <= unsold, "Waste exceeds unsold servings.");
            require(
                    db.number(
                                    """
                SELECT count(*) FROM dukan_khata.financial_adjustments
                WHERE business_id=? AND batch_id=? AND voided_at IS NULL
                """,
                                    businessId,
                                    request.batchId())
                            == 0,
                    "Reverse the existing waste entry first.");
            amount =
                    DayEntryLedger.soldCost(
                            longValue(row, "total_cost_paise")
                                    - longValue(row, "sold_servings_cost_paise"),
                            unsold,
                            request.servings());
        } else {
            require(
                    request.batchId() == null
                            && request.servings() == 0
                            && !"NONE".equals(request.method()),
                    "Choose Cash or UPI.");
            long available =
                    longValue(entry, "CASH".equals(request.method()) ? "cash_paise" : "upi_paise");
            long used =
                    db.number(
                            """
                SELECT coalesce(sum(amount_paise),0) FROM dukan_khata.financial_adjustments
                WHERE business_id=? AND day_entry_id=? AND method=? AND voided_at IS NULL
                """,
                            businessId,
                            request.dayEntryId(),
                            request.method());
            require(money(amount) <= available - used, "Refund exceeds original receipts.");
        }
        long id =
                db.insert(
                        """
            INSERT INTO dukan_khata.financial_adjustments
            (business_id,day_entry_id,request_id,kind,method,batch_id,servings,amount_paise,reason,created_by)
            VALUES (?,?,?,?,?,?,?,?,?,?)
            """,
                        businessId,
                        request.dayEntryId(),
                        request.requestId(),
                        request.kind(),
                        request.method(),
                        request.batchId(),
                        request.servings(),
                        amount,
                        request.reason().trim(),
                        support.currentUserId());
        support.recordCompletedRequest(businessId, "FINANCE", request.requestId(), request, id);
        return load(businessId, id);
    }

    @Transactional
    public Map<String, Object> reverse(long businessId, long id, LedgerRequests.Reason reason) {
        support.lockActiveBusiness(businessId);
        db.write(
                """
            UPDATE dukan_khata.financial_adjustments SET voided_at=now(),void_reason=?
            WHERE business_id=? AND id=? AND voided_at IS NULL
            """,
                reason.reason().trim(),
                businessId,
                id);
        return load(businessId, id);
    }
}
