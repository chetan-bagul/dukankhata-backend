package com.dukanKhataBackend.demo.modules.operations;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Validates production, sales, collections, and correction inputs for Day Entry. */
public final class DayEntryRequests {
    private DayEntryRequests() {}

    public record Produced(
            @Positive long productId,
            @NotNull @Positive @Digits(integer = 6, fraction = 3) BigDecimal batchCount,
            @PositiveOrZero @Max(1000000000) Long actualServings,
            @PositiveOrZero @Max(1000000000) Long actualSoldServings,
            @Positive Integer expectedRecipeVersion) {}

    public record Sold(@Positive long productId, @Positive @Max(1000000) long quantity) {}

    public record Entry(
            @NotNull UUID requestId,
            @NotNull LocalDate businessDate,
            @PositiveOrZero long expectedDailyRevision,
            @NotNull @Size(max = 100) List<@NotNull @Valid Produced> production,
            @NotNull @Size(max = 100) List<@NotNull @Valid Sold> sales,
            @PositiveOrZero @Max(99999999999999L) long cashPaise,
            @PositiveOrZero @Max(99999999999999L) long upiPaise,
            @PositiveOrZero @Max(99999999999999L) long creditGivenPaise,
            @PositiveOrZero @Max(99999999999999L) long creditReceivedPaise,
            @Size(max = 1000) String notes,
            @Size(max = 64) String creditLedgerToken) {
        public Entry(
                UUID requestId,
                LocalDate businessDate,
                long expectedDailyRevision,
                List<Produced> production,
                List<Sold> sales,
                long cashPaise,
                long upiPaise,
                long creditGivenPaise,
                long creditReceivedPaise,
                String notes) {
            this(
                    requestId,
                    businessDate,
                    expectedDailyRevision,
                    production,
                    sales,
                    cashPaise,
                    upiPaise,
                    creditGivenPaise,
                    creditReceivedPaise,
                    notes,
                    null);
        }

        LegacyEntry legacyPayload() {
            return new LegacyEntry(
                    requestId,
                    businessDate,
                    expectedDailyRevision,
                    production,
                    sales,
                    cashPaise,
                    upiPaise,
                    creditGivenPaise,
                    creditReceivedPaise,
                    notes);
        }
    }

    public record LegacyEntry(
            UUID requestId,
            LocalDate businessDate,
            long expectedDailyRevision,
            List<Produced> production,
            List<Sold> sales,
            long cashPaise,
            long upiPaise,
            long creditGivenPaise,
            long creditReceivedPaise,
            String notes) {}

    public record Correction(
            @Positive long originalId,
            @NotBlank @Size(max = 450) String reason,
            @NotNull @Valid Entry entry) {}
}
