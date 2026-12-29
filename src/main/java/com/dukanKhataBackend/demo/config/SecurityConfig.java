package com.dukanKhataBackend.demo.config;

import com.dukanKhataBackend.demo.security.SessionActivityFilter;
import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/** Configures session authentication, CSRF, CORS, and the owner-only API routes. */
@Configuration
@EnableWebSecurity
public class SecurityConfig {
    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    public SessionAuthenticationStrategy sessionAuthenticationStrategy() {
        return new ChangeSessionIdAuthenticationStrategy();
    }

    @Bean
    public UrlBasedCorsConfigurationSource apiCorsConfigurationSource(
            @Value("${app.cors.allowed-origins:}") List<String> allowedOrigins
    ) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(allowedOrigins);
        cors.setAllowCredentials(true);
        cors.setExposedHeaders(List.of("X-Session-Timeout", "Retry-After"));
        cors.setAllowedMethods(List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE"));
        cors.setAllowedHeaders(List.of(HttpHeaders.CONTENT_TYPE, "X-CSRF-TOKEN"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/**", cors);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            UserRepository users,
            @Value("${app.session.timeout-seconds:900}") int timeoutSeconds,
            SecurityContextRepository securityContextRepository,
            CsrfTokenRepository csrfTokenRepository,
            UrlBasedCorsConfigurationSource apiCorsConfigurationSource
    ) throws Exception {
        http
                .cors(cors -> cors.configurationSource(apiCorsConfigurationSource))
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokenRepository))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository)
                        .requireExplicitSave(true))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(fixation -> fixation.changeSessionId()))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf", "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login").permitAll()
                        .anyRequest().hasRole("OWNER"))
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint((request, response, error) -> writeJsonResponse(
                                response, HttpServletResponse.SC_UNAUTHORIZED, """
                                {
                                  "success": false,
                                  "message": "Authentication required",
                                  "data": null
                                }
                                """))
                        .accessDeniedHandler((request, response, error) -> writeJsonResponse(
                                response, HttpServletResponse.SC_FORBIDDEN, """
                                {
                                  "success": false,
                                  "message": "Access denied or invalid CSRF token",
                                  "data": null
                                }
                                """)))
                .logout(logout -> logout
                        .logoutUrl("/api/v1/auth/logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("DUKAN_SESSION")
                        .logoutSuccessHandler((request, response, authentication) -> writeJsonResponse(
                                response, HttpServletResponse.SC_OK, """
                                {
                                  "success": true,
                                  "message": "Logout successful",
                                  "data": null
                                }
                                """)))
                .addFilterBefore(new SessionActivityFilter(users, timeoutSeconds), AuthorizationFilter.class);

        return http.build();
    }

    private static void writeJsonResponse(HttpServletResponse response, int status, String body)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write(body);
    }
}
