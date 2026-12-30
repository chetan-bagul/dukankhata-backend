package com.dukanKhataBackend.demo.modules.operations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Validates customer profiles, credit lines, and payment request bodies. */
public final class CustomerCreditRequests {
    private CustomerCreditRequests() {}

    public record CreateCustomer(
            @NotNull UUID requestId,
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Pattern(regexp = "[0-9]{10}") String phone,
            @Size(max = 500) String address,
            @Size(max = 500) String notes,
            @PositiveOrZero @Max(99999999999999L) long openingBalancePaise) {}

    public record EditCustomer(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Pattern(regexp = "[0-9]{10}") String phone,
            @Size(max = 500) String address,
            @Size(max = 500) String notes) {}

    public record Item(
            @Positive long productId,
            @Positive @Max(1000000) long quantity,
            @Positive @Max(99999999999999L) long expectedUnitPricePaise) {}

    public record GiveCredit(
            @NotNull UUID requestId,
            @NotNull LocalDate date,
            @NotNull @Size(max = 100) List<@NotNull @Valid Item> items,
            @PositiveOrZero @Max(99999999999999L) long cashAdvancePaise,
            @Size(max = 1000) String notes) {}

    public record ReceivePayment(
            @NotNull UUID requestId,
            @NotNull LocalDate date,
            @Positive @Max(99999999999999L) long amountPaise,
            @NotBlank @Pattern(regexp = "CASH|UPI|BANK_TRANSFER") String paymentMethod,
            @Size(max = 1000) String notes) {}
}
