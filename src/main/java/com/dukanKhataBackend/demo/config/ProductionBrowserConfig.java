package com.dukanKhataBackend.demo.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@Profile("prod")
class ProductionBrowserConfig {
    @Bean
    @Lazy(false)
    ProductionBrowserPolicy productionBrowserPolicy(
            @Value("${app.session.cookie-secure}") boolean secure,
            @Value("${app.session.timeout-seconds}") int timeout,
            @Value("${app.cors.allowed-origins}") List<String> origins,
            Environment environment) {
        if (environment.matchesProfiles("dev")) {
            throw new IllegalStateException("Activate prod without dev");
        }
        return new ProductionBrowserPolicy(secure, timeout, origins);
    }
}
