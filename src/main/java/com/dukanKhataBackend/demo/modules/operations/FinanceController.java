package com.dukanKhataBackend.demo.modules.operations;

import com.dukanKhataBackend.demo.common.response.ApiResponse;

import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** Exposes the financial report and routes for refunds, discounts, and waste. */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}")
public class FinanceController {
    private final FinancialReports reports;
    private final FinancialAdjustments adjustments;

    public FinanceController(FinancialReports reports, FinancialAdjustments adjustments) {
        this.reports = reports;
        this.adjustments = adjustments;
    }

    @PostMapping("/financial-adjustments")
    public ApiResponse<Object> create(
            @PathVariable long businessId,
            @jakarta.validation.Valid @RequestBody FinancialAdjustments.Adjustment request) {
        return ApiResponse.success(
                "Success", LedgerStore.view(adjustments.create(businessId, request)));
    }

    @PostMapping("/financial-adjustments/{id}/reverse")
    public ApiResponse<Object> reverse(
            @PathVariable long businessId,
            @PathVariable long id,
            @jakarta.validation.Valid @RequestBody LedgerRequests.Reason reason) {
        return ApiResponse.success(
                "Success", LedgerStore.view(adjustments.reverse(businessId, id, reason)));
    }

    @GetMapping({"/financial-report", "/dashboard"})
    public ApiResponse<Object> get(
            @PathVariable long businessId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return ApiResponse.success(
                "Success", LedgerStore.view(reports.summary(businessId, from, to)));
    }
}
