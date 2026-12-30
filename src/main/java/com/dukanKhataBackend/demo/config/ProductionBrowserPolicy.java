package com.dukanKhataBackend.demo.config;

import java.net.URI;
import java.util.List;

/** Validate resolved settings before serving credentialed browser requests. */
record ProductionBrowserPolicy(boolean secure, int timeoutSeconds, List<String> origins) {
    ProductionBrowserPolicy {
        if (!secure) {
            throw new IllegalStateException("The prod profile requires COOKIE_SECURE=true");
        }
        if (timeoutSeconds != 900) {
            throw new IllegalStateException("The prod profile requires SESSION_TIMEOUT_SECONDS=900");
        }
        if (origins == null || origins.isEmpty() || !origins.stream().allMatch(ProductionBrowserPolicy::valid)) {
            throw new IllegalStateException(
                    "Set CORS_ALLOWED_ORIGINS to exact HTTPS origins without paths or trailing slashes");
        }
        origins = List.copyOf(origins);
    }

    private static boolean valid(String origin) {
        if (origin == null || origin.isBlank()) return false;
        try {
            URI uri = URI.create(origin);
            String host = uri.getHost();
            if (host == null || !"https".equals(uri.getScheme())) return false;
            int port = uri.getPort();
            if (port == 0 || port > 65535) return false;
            // Rebuild the browser origin to exclude credentials, paths, queries and fragments.
            return origin.equals("https://" + host + (port == -1 ? "" : ":" + port));
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }
}
