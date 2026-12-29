package com.dukanKhataBackend.demo.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.core.env.Environment;

/** Before bean creation, including Flyway. Supports the documented single-node configuration. */
public final class LaunchPolicy {
    private LaunchPolicy() {}
    private static final Pattern JDBC = Pattern.compile(
        "jdbc:postgresql://[A-Za-z0-9.-]+(?::[0-9]{1,5})?/[A-Za-z0-9_-]+[?]sslmode=verify-full&sslrootcert=(/[A-Za-z0-9._/-]+)");

    public static void validate(Environment e) {
        validate(e, p -> Files.isRegularFile(p) && Files.isReadable(p));
    }
    static void validate(Environment e, java.util.function.Predicate<Path> readable) {
        if (e.matchesProfiles("localqa")) {
            if (e.matchesProfiles("prod","dev")) throw new IllegalStateException("Use localqa alone");
            String url=e.getProperty("spring.datasource.url","");
            if (!List.of("jdbc:postgresql://127.0.0.1:15432/postgres",
                         "jdbc:postgresql://postgres:5432/postgres").contains(url)) {
                throw new IllegalStateException("Local QA requires a disposable database");
            }
            return;
        }
        if (!e.matchesProfiles("prod")) {
            if (!e.matchesProfiles("dev","redis-test")) {
                throw new IllegalStateException("Choose localqa, dev or prod explicitly. See START-HERE.md");
            }
            return;
        }
        if (e.matchesProfiles("dev","redis-test")) throw new IllegalStateException("Incompatible prod profiles");
        for (String key : List.of("spring.flyway.url","spring.data.redis.url","spring.datasource.jndi-name",
                "spring.datasource.hikari.jdbc-url","spring.data.redis.sentinel.master","spring.data.redis.cluster.nodes")) {
            if (e.containsProperty(key)) throw new IllegalStateException("Unsupported staging override: "+key);
        }
        var match=JDBC.matcher(e.getProperty("spring.datasource.url",""));
        if (!match.matches() || !readable.test(Path.of(match.group(1)))) {
            throw new IllegalStateException("Use the documented verify-full JDBC URL with a readable absolute CA file");
        }
        String host=e.getProperty("spring.data.redis.host","");
        boolean tls=e.getProperty("spring.data.redis.ssl.enabled",Boolean.class,false);
        boolean local="127.0.0.1".equals(host) && e.getProperty("app.allow-loopback-redis",Boolean.class,false);
        if (host.isBlank() || (!tls && !local) || e.getProperty("spring.data.redis.password","").isBlank()) {
            throw new IllegalStateException("Redis needs credentials and TLS unless explicitly allowed on 127.0.0.1");
        }
        if (e.getProperty("spring.flyway.enabled",Boolean.class,false)
                && !"STAGING".equals(e.getProperty("app.migration-approval"))) {
            throw new IllegalStateException("Staging migration approval missing");
        }
        new ProductionBrowserPolicy(e.getProperty("app.session.cookie-secure",Boolean.class,false),
            e.getProperty("app.session.timeout-seconds",Integer.class,0),
            List.of(e.getProperty("app.cors.allowed-origins","").split(",",-1)));
    }
}
