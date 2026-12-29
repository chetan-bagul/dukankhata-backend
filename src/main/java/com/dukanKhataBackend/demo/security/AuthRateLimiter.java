package com.dukanKhataBackend.demo.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class AuthRateLimiter {
    // A fixed expiry and increment in one Redis operation, shared across app instances.
    private static final DefaultRedisScript<Long> COUNT = new DefaultRedisScript<>("""
            local n = redis.call('INCR', KEYS[1])
            local ttl = redis.call('TTL', KEYS[1])
            if n == 1 or ttl < 0 then
                redis.call('EXPIRE', KEYS[1], ARGV[1])
                ttl = tonumber(ARGV[1])
            end
            if n > tonumber(ARGV[2]) then return math.max(1, ttl) end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final int window, accountLimit, sourceLimit;

    public AuthRateLimiter(StringRedisTemplate redis,
            @Value("${app.auth.limit.window:60}") int window,
            @Value("${app.auth.limit.account:5}") int accountLimit,
            @Value("${app.auth.limit.source:30}") int sourceLimit) {
        if (Math.min(window, Math.min(accountLimit, sourceLimit)) < 1)
            throw new IllegalArgumentException("Authentication limits must be positive");
        this.redis = redis;
        this.window = window;
        this.accountLimit = accountLimit;
        this.sourceLimit = sourceLimit;
    }

    public void check(String action, String account, String source) {
        count(action + ":ip:", source, sourceLimit);
        count(action + ":account:", account.trim().toLowerCase(Locale.ROOT), accountLimit);
    }

    private void count(String scope, String identifier, int limit) {
        String key = "dukankhata:auth-limit:" + scope + digest(identifier);
        Long retry = redis.execute(COUNT, List.of(key), Integer.toString(window), Integer.toString(limit));
        if (retry == null) throw new IllegalStateException("Rate limit unavailable");
        if (retry > 0) throw new Limited(retry);
    }

    private static String digest(String input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static final class Limited extends RuntimeException {
        public final long seconds;
        public Limited(long seconds) { this.seconds = seconds; }
    }
}
