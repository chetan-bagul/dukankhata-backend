package com.dukanKhataBackend.demo.modules.operations;

import static com.dukanKhataBackend.demo.modules.operations.LedgerRequests.*;

import com.dukanKhataBackend.demo.common.response.ApiResponse;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** Routes expense, purchase, and production requests to their respective ledgers. */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}")
public class OperationsController {
    private final ExpenseLedger expenses;
    private final PurchaseLedger purchases;
    private final ProductionLedger production;

    public OperationsController(
            ExpenseLedger expenses, PurchaseLedger purchases, ProductionLedger production) {
        this.expenses = expenses;
        this.purchases = purchases;
        this.production = production;
    }

    private ApiResponse<Object> ok(Object data) {
        return ApiResponse.success("Success", LedgerStore.view(data));
    }

    @GetMapping("/expenses/categories")
    public ApiResponse<Object> categories(@PathVariable long businessId) {
        return ok(expenses.categories(businessId));
    }

    @PostMapping("/expenses/categories")
    public ApiResponse<Object> category(
            @PathVariable long businessId, @Valid @RequestBody Category request) {
        return ok(expenses.category(businessId, request));
    }

    @PutMapping("/expenses/categories/{id}")
    public ApiResponse<Object> rename(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody Category request) {
        return ok(expenses.renameCategory(businessId, id, request));
    }

    @PostMapping("/expenses/categories/{id}/archive")
    public ApiResponse<Object> archive(@PathVariable long businessId, @PathVariable long id) {
        return ok(expenses.archive(businessId, id));
    }

    @GetMapping("/expenses")
    public ApiResponse<Object> expenses(
            @PathVariable long businessId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String categoryType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ok(
                expenses.list(
                        businessId,
                        from,
                        to,
                        source,
                        categoryId,
                        status,
                        paymentStatus,
                        categoryType,
                        page,
                        size));
    }

    @GetMapping("/expenses/summary")
    public ApiResponse<Object> summary(
            @PathVariable long businessId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to) {
        return ok(expenses.summary(businessId, from, to));
    }

    @GetMapping("/expenses/cashflow")
    public ApiResponse<Object> cashflow(
            @PathVariable long businessId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ok(expenses.cashflow(businessId, from, to, page, size));
    }

    @GetMapping("/expenses/{id}")
    public ApiResponse<Object> expense(@PathVariable long businessId, @PathVariable long id) {
        return ok(expenses.detail(businessId, id));
    }

    @PostMapping("/expenses")
    public ApiResponse<Object> createExpense(
            @PathVariable long businessId, @Valid @RequestBody Expense request) {
        return ok(expenses.create(businessId, request));
    }

    @PutMapping("/expenses/{id}")
    public ApiResponse<Object> editExpense(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody EditExpense request) {
        return ok(expenses.update(businessId, id, request));
    }

    @PostMapping("/expenses/{id}/cancel")
    public ApiResponse<Object> cancelExpense(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody Reason request) {
        return ok(expenses.cancel(businessId, id, request));
    }

    @PostMapping("/expenses/{id}/payments")
    public ApiResponse<Object> payment(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody Payment request) {
        return ok(expenses.pay(businessId, id, request));
    }

    @PostMapping("/expenses/{id}/payments/{paymentId}/void")
    public ApiResponse<Object> voidPayment(
            @PathVariable long businessId,
            @PathVariable long id,
            @PathVariable long paymentId,
            @Valid @RequestBody Reason request) {
        return ok(expenses.voidPayment(businessId, id, paymentId, request));
    }

    @GetMapping("/purchases/catalog")
    public ApiResponse<Object> catalog(@PathVariable long businessId) {
        return ok(purchases.catalog(businessId));
    }

    @GetMapping("/purchases")
    public ApiResponse<Object> purchases(
            @PathVariable long businessId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ok(purchases.list(businessId, from, to, page, size));
    }

    @GetMapping("/purchases/{id}")
    public ApiResponse<Object> purchase(@PathVariable long businessId, @PathVariable long id) {
        return ok(purchases.detail(businessId, id));
    }

    @PostMapping("/purchases")
    public ApiResponse<Object> createPurchase(
            @PathVariable long businessId, @Valid @RequestBody Purchase request) {
        return ok(purchases.create(businessId, request));
    }

    @PostMapping("/purchases/{id}/cancel")
    public ApiResponse<Object> cancelPurchase(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody Reason request) {
        return ok(purchases.cancel(businessId, id, request));
    }

    @GetMapping("/production")
    public ApiResponse<Object> production(
            @PathVariable long businessId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ok(production.list(businessId, from, to, page, size));
    }

    @GetMapping("/production/{id}")
    public ApiResponse<Object> batch(@PathVariable long businessId, @PathVariable long id) {
        return ok(production.detail(businessId, id));
    }

    @PostMapping("/production/preview")
    public ApiResponse<Object> preview(
            @PathVariable long businessId, @Valid @RequestBody Production request) {
        return ok(production.preview(businessId, request));
    }

    @PostMapping("/production")
    public ApiResponse<Object> produce(
            @PathVariable long businessId, @Valid @RequestBody Production request) {
        return ok(production.create(businessId, request));
    }

    @PostMapping("/production/{id}/cancel")
    public ApiResponse<Object> cancelBatch(
            @PathVariable long businessId,
            @PathVariable long id,
            @Valid @RequestBody Reason request) {
        return ok(production.cancel(businessId, id, request));
    }
}
