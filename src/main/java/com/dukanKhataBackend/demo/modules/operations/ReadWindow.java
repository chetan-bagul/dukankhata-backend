package com.dukanKhataBackend.demo.modules.operations;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.ToLongFunction;

/** Inclusive dashboard dates and exclusive keyset cursors. */
public final class ReadWindow {
    private ReadWindow() {}

    public record Dates(LocalDate from, LocalDate to) {}
    public record Page<T>(List<T> content, boolean hasMore, Long nextCursor) {}

    public static Dates dates(LocalDate from, LocalDate to, LocalDate today) {
        LocalDate end = to == null ? today : to;
        if (end.getYear() < 1900 || end.getYear() > 9999) throw new BusinessException("Invalid end date");
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.getYear() < 1900 || start.isAfter(end) || ChronoUnit.DAYS.between(start, end) >= 366) {
            throw new BusinessException("Choose a range of 1 to 366 days from 1900 onwards");
        }
        return new Dates(start, end);
    }

    public static void validate(Long before, int size) {
        if (size < 1 || size > 100 || (before != null && before < 1)) {
            throw new BusinessException("Use a positive cursor and a size from 1 to 100");
        }
    }

    public static <T> Page<T> page(List<T> rows, int size, ToLongFunction<T> cursor) {
        validate(null, size);
        boolean more = rows.size() > size;
        var slice = List.copyOf(rows.subList(0, Math.min(rows.size(), size)));
        return new Page<>(slice, more, more ? cursor.applyAsLong(slice.getLast()) : null);
    }
}
