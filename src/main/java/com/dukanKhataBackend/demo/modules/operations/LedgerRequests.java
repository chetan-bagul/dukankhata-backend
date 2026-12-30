package com.dukanKhataBackend.demo.modules.operations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Amounts are integer paise. Quantity inputs are decimal, not binary floats. */
/** Validates the request bodies shared by expense, purchase, and production endpoints. */
public final class LedgerRequests {
    private LedgerRequests() {}

    public record Payment(
            @NotNull UUID requestId,
            @Positive @Max(99999999999999L) long amountPaise,
            @NotBlank @Pattern(regexp = "CASH|UPI|CARD|BANK_TRANSFER") String paymentMethod,
            @NotNull LocalDate paymentDate,
            @Size(max = 100) String referenceNumber,
            @Size(max = 500) String notes) {}

    public record Expense(
            @NotNull UUID requestId,
            @Positive long categoryId,
            @NotBlank @Size(max = 150) String name,
            @NotNull LocalDate expenseDate,
            @Positive @Max(99999999999999L) long amountPaise,
            LocalDate dueDate,
            @Size(max = 1000) String notes,
            @Valid Payment initialPayment) {}

    public record EditExpense(
            @com.fasterxml.jackson.annotation.JsonAlias("version")
            @NotNull(message = "Reopen this expense in the updated app before saving") @PositiveOrZero Long expectedVersion,
            @NotNull UUID requestId,
            @Positive long categoryId,
            @NotBlank @Size(max = 150) String name,
            @NotNull LocalDate expenseDate,
            @Positive @Max(99999999999999L) long amountPaise,
            LocalDate dueDate,
            @Size(max = 1000) String notes,
            @Valid Payment initialPayment) {}

    public record Category(@NotBlank @Size(max = 100) String name) {}

    public record Reason(@NotBlank @Size(max = 500) String reason) {}

    public record PurchaseLine(
            @NotBlank @Pattern(regexp = "INGREDIENT|PRODUCT") String itemType,
            @Positive long itemId,
            @NotNull @Positive @Digits(integer = 12, fraction = 3) BigDecimal quantity,
            @NotBlank @Pattern(regexp = "ML|GRAM|PIECE|LITRE|KG|PACKAGE") String unit,
            Long packageId,
            @Positive @Max(99999999999999L) long lineTotalPaise) {}

    public record Purchase(
            @NotNull UUID requestId,
            @NotNull LocalDate purchaseDate,
            @Size(max = 150) String supplierName,
            @Size(max = 100) String invoiceNumber,
            @Size(max = 1000) String notes,
            @NotEmpty @Size(max = 100) List<@Valid @NotNull PurchaseLine> items,
            @Valid Payment initialPayment) {}

    public record Production(
            @NotNull UUID requestId,
            @Positive long productId,
            @NotNull LocalDate productionDate,
            @NotNull @Positive @Digits(integer = 8, fraction = 3) BigDecimal batchCount,
            @PositiveOrZero Long actualServings,
            @Positive Integer expectedRecipeVersion,
            @Size(max = 1000) String notes) {}
}
