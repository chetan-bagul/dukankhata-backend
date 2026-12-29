package com.dukanKhataBackend.demo.modules.operations;

import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Runs parameterized ledger queries and converts database rows into API response data. */
@Repository
public class LedgerStore {
    private final JdbcTemplate jdbc;

    public LedgerStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> rows(String sql, Object... args) {
        return jdbc.queryForList(sql, args);
    }

    public Map<String, Object> one(String sql, Object... args) {
        var rows = rows(sql, args);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Record not found");
        }
        return rows.getFirst();
    }

    public long number(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    public long insert(String sql, Object... args) {
        return number(sql + " RETURNING id", args);
    }

    public int updateCount(String sql, Object... args) {
        return jdbc.update(sql, args);
    }

    public void write(String sql, Object... args) {
        jdbc.update(sql, args);
    }

    public static Object view(Object value) {
        if (value instanceof Map<?, ?> row) {
            Map<String, Object> result = new LinkedHashMap<>();
            row.forEach((column, cell) -> result.put(toCamelCase(column.toString()), view(cell)));
            return result;
        }
        if (value instanceof List<?> rows) {
            return rows.stream().map(LedgerStore::view).toList();
        }
        if (value instanceof Date date) {
            return date.toLocalDate().toString();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant().toString();
        }
        return value;
    }

    private static String toCamelCase(String column) {
        StringBuilder key = new StringBuilder();
        boolean capitalizeNext = false;
        for (char character : column.toCharArray()) {
            if (character == '_') {
                capitalizeNext = true;
            } else {
                key.append(capitalizeNext ? Character.toUpperCase(character) : character);
                capitalizeNext = false;
            }
        }
        return key.toString();
    }
}
