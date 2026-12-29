package com.dukanKhataBackend.demo.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.config.SessionRepositoryCustomizer;
import org.springframework.session.data.redis.RedisSessionRepository;
import org.springframework.session.data.redis.config.annotation.web.http.EnableRedisHttpSession;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;

import java.time.Duration;

@Configuration
@EnableRedisHttpSession(redisNamespace = "dukankhata:session")
public class SessionConfig {

    @Bean
    public SessionRepositoryCustomizer<RedisSessionRepository> sessionRepositoryCustomizer(
            @Value("${app.session.timeout-seconds:900}") long timeoutSeconds) {

        if (timeoutSeconds < 1) throw new IllegalArgumentException("Session timeout must be positive");
        return repository ->
                repository.setDefaultMaxInactiveInterval(Duration.ofSeconds(timeoutSeconds));
    }

    @Bean
    public CookieSerializer cookieSerializer(
            @Value("${app.session.cookie-secure:true}") boolean secureCookie) {

        DefaultCookieSerializer serializer = new DefaultCookieSerializer();

        serializer.setCookieName("DUKAN_SESSION");

        serializer.setUseHttpOnlyCookie(true);

        serializer.setUseSecureCookie(secureCookie);

        serializer.setSameSite("Lax");

        serializer.setCookiePath("/");

        serializer.setCookieMaxAge(-1);

        return serializer;
    }
}
