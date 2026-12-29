package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.DayEntryRequests.*;
import static com.dukanKhataBackend.demo.modules.operations.LedgerRequests.Reason;

import com.dukanKhataBackend.demo.common.response.ApiResponse;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** Exposes daily previews, revisions, and corrections for a business. */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/day-entries")
public class DayEntryController {
    private final DayEntryLedger ledger;

    public DayEntryController(DayEntryLedger ledger) {
        this.ledger = ledger;
    }

    private ApiResponse<Object> ok(Object data) {
        return ApiResponse.success("Success", LedgerStore.view(data));
    }

    @GetMapping("/catalog")
    public ApiResponse<Object> catalog(@PathVariable long businessId) {
        return ok(ledger.catalog(businessId));
    }

    @GetMapping("/day")
    public ApiResponse<Object> day(@PathVariable long businessId, @RequestParam LocalDate date,
            @RequestParam(required=false) Long beforeRevision) {
        return ok(ledger.day(businessId, date, beforeRevision));
    }

    @GetMapping("/summary")
    public ApiResponse<Object> summary(
            @PathVariable long businessId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return ok(ledger.summary(businessId, from, to));
    }

    @GetMapping
    public ApiResponse<Object> list(
            @PathVariable long businessId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ok(ledger.list(businessId, from, to, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<Object> detail(@PathVariable long businessId, @PathVariable long id) {
        return ok(ledger.detail(businessId, id));
    }

    @PostMapping("/preview")
    public ApiResponse<Object> preview(
            @PathVariable long businessId, @Valid @RequestBody Entry request) {
        return ok(ledger.preview(businessId, request));
    }

    @PostMapping
    public ApiResponse<Object> create(
            @PathVariable long businessId, @Valid @RequestBody Entry request) {
        return ok(ledger.create(businessId, request));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<Object> cancel(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody Reason request) {
        return ok(ledger.cancel(businessId, id, request));
    }

    @PostMapping("/{id}/edit/preview")
    public ApiResponse<Object> previewEdit(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody Correction request) {
        return ok(ledger.correct(businessId, id, request, true));
    }

    @PostMapping("/{id}/edit")
    public ApiResponse<Object> edit(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody Correction request) {
        return ok(ledger.correct(businessId, id, request, false));
    }
}
