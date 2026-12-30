package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.CustomerCreditRequests.*;

import com.dukanKhataBackend.demo.common.response.ApiResponse;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** Handles customer profiles, credit sales, payments, and transaction reversals. */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/customers")
public class CustomerCreditController {
    private final CustomerCreditLedger ledger;

    public CustomerCreditController(CustomerCreditLedger ledger) {
        this.ledger = ledger;
    }

    private ApiResponse<Object> ok(Object data) {
        return ApiResponse.success("Success", LedgerStore.view(data));
    }

    @GetMapping
    public ApiResponse<Object> list(@PathVariable long businessId) {
        return ok(ledger.list(businessId));
    }

    @GetMapping("/{id}")
    public ApiResponse<Object> detail(@PathVariable long businessId, @PathVariable long id) {
        return ok(ledger.detail(businessId, id));
    }

    @PostMapping
    public ApiResponse<Object> create(
            @PathVariable long businessId, @Valid @RequestBody CreateCustomer request) {
        return ok(ledger.create(businessId, request));
    }

    @PutMapping("/{id}")
    public ApiResponse<Object> edit(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody EditCustomer request) {
        return ok(ledger.edit(businessId, id, request));
    }

    @PatchMapping("/{id}/archive")
    public ApiResponse<Object> archive(@PathVariable long businessId, @PathVariable long id) {
        return ok(ledger.setActive(businessId, id, false));
    }

    @PatchMapping("/{id}/restore")
    public ApiResponse<Object> restore(@PathVariable long businessId, @PathVariable long id) {
        return ok(ledger.setActive(businessId, id, true));
    }

    @PostMapping("/{id}/credits")
    public ApiResponse<Object> credit(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody GiveCredit request) {
        return ok(ledger.give(businessId, id, request));
    }

    @PostMapping("/{id}/payments")
    public ApiResponse<Object> payment(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody ReceivePayment request) {
        return ok(ledger.receive(businessId, id, request));
    }

    @GetMapping("/daily")
    public ApiResponse<Object> daily(@PathVariable long businessId, @RequestParam LocalDate date) {
        return ok(ledger.daily(businessId, date));
    }

    @PatchMapping("/{id}/transactions/{tx}/reverse")
    public ApiResponse<Object> reverse(
            @PathVariable long businessId,
            @PathVariable long id,
            @PathVariable long tx,
            @Valid @RequestBody LedgerRequests.Reason request) {
        return ok(ledger.reverse(businessId, id, tx, request));
    }
}
