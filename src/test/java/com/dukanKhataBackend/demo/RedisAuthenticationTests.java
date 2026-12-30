package com.dukanKhataBackend.demo;

import com.dukanKhataBackend.demo.common.exception.GlobalExceptionHandler;
import com.dukanKhataBackend.demo.common.util.CurrentUserUtil;
import com.dukanKhataBackend.demo.config.*;
import com.dukanKhataBackend.demo.config.CacheActivationConfig;
import com.dukanKhataBackend.demo.modules.auth.controller.AuthController;
import com.dukanKhataBackend.demo.modules.auth.service.AuthService;
import com.dukanKhataBackend.demo.modules.auth.service.SessionAuthService;
import com.dukanKhataBackend.demo.modules.business.controller.BusinessController;
import com.dukanKhataBackend.demo.modules.business.entity.Business;
import com.dukanKhataBackend.demo.modules.business.mapper.BusinessMapper;
import com.dukanKhataBackend.demo.modules.business.repository.BusinessRepository;
import com.dukanKhataBackend.demo.modules.business.service.BusinessCacheService;
import com.dukanKhataBackend.demo.modules.business.service.impl.BusinessServiceImpl;
import com.dukanKhataBackend.demo.modules.ingredient.cache.IngredientPackageCacheService;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;
import com.dukanKhataBackend.demo.modules.ingredient.mapper.IngredientPackageMapper;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;
import com.dukanKhataBackend.demo.modules.user.controller.UserController;
import com.dukanKhataBackend.demo.modules.user.entity.User;
import com.dukanKhataBackend.demo.modules.user.mapper.UserMapper;
import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;
import com.dukanKhataBackend.demo.modules.user.service.UserProfileCacheService;
import com.dukanKhataBackend.demo.modules.user.service.impl.UserServiceImpl;
import com.dukanKhataBackend.demo.security.CustomUserDetailsService;
import com.dukanKhataBackend.demo.security.SessionPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@EnabledIfEnvironmentVariable(named = "RUN_REDIS_AUTH_TESTS", matches = "true")
@SpringBootTest(classes = RedisAuthenticationTests.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
                "spring.flyway.enabled=false",
                "spring.data.redis.host=127.0.0.1",
                "spring.data.redis.url=redis://127.0.0.1:16379/15",
                "spring.data.redis.port=16379",
                "spring.data.redis.database=15",
                "spring.data.redis.password=",
                "spring.data.redis.username=",
                "spring.data.redis.ssl.enabled=false",
                "app.session.cookie-secure=false",
                "app.session.timeout-seconds=900",
                "logging.level.org.springframework.security=INFO"
        })
class RedisAuthenticationTests {

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({com.dukanKhataBackend.demo.security.AuthRateLimiter.class, SecurityConfig.class, SessionConfig.class, PasswordConfig.class,
            AuthenticationConfig.class, CacheActivationConfig.class, AuthController.class,
            SessionAuthService.class, CustomUserDetailsService.class, UserMapper.class,
            BusinessController.class, BusinessServiceImpl.class, BusinessCacheService.class,
            BusinessMapper.class, UserController.class, UserServiceImpl.class,
            UserProfileCacheService.class, CurrentUserUtil.class, GlobalExceptionHandler.class,
            IngredientPackageCacheService.class, IngredientPackageMapper.class})
    static class TestApplication {
    }

    @MockitoBean UserRepository users;
    @MockitoBean BusinessRepository businesses;
    @MockitoBean IngredientPackageRepository packages;
    @MockitoBean AuthService registration;
    @Autowired PasswordEncoder passwords;
    @Autowired SessionRepository<?> sessions;
    @Autowired ObjectMapper json;
    @Autowired IngredientPackageCacheService packageCache;
    @Autowired StringRedisTemplate redis;
    @Autowired CacheManager cacheManager;
    @LocalServerPort int port;

    private final CookieManager cookies = new CookieManager();
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

    @Test
    void redisCacheEvictionWaitsForCommit() {
        var cache = cacheManager.getCache("test");
        assertNotNull(cache);
        String key = "transaction-test:" + UUID.randomUUID();
        cache.put(key, "fixture");
        try {
            TransactionSynchronizationManager.initSynchronization();
            try {
                cache.evict(key);
                assertEquals("fixture", cache.get(key, String.class));
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
            assertEquals("fixture", cache.get(key, String.class));

            TransactionSynchronizationManager.initSynchronization();
            try {
                cache.evict(key);
                assertEquals("fixture", cache.get(key, String.class));
                TransactionSynchronizationManager.getSynchronizations()
                        .forEach(TransactionSynchronization::afterCommit);
                assertNull(cache.get(key));
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
        } finally {
            cache.evict(key);
        }
    }

    @Test
    void loginAndCsrfRefreshPreserveTheRedisSession() throws Exception {
        long ownerId = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        String email = "redis-auth@example.test";
        String password = UUID.randomUUID().toString();
        User owner = User.builder().id(ownerId).email(email).name("Test owner")
                .passwordHash(passwords.encode(password)).build();
        when(users.findByEmail(email)).thenReturn(Optional.of(owner));
        when(users.findById(ownerId)).thenReturn(Optional.of(owner));
        Business owned = Business.builder().id(101L).ownerId(ownerId).name("Fixture business").build();
        when(businesses.findAllByOwnerIdOrderByCreatedAtDesc(ownerId)).thenReturn(List.of(owned));
        when(businesses.findByIdAndOwnerId(101L, ownerId)).thenReturn(Optional.of(owned));
        String auth = "/api/v1/auth/";
        String business = "/api/v1/businesses";

        assertEquals(401, get(business).statusCode());
        var firstCsrf = csrf();
        String anonymous = sessionId();
        var login = post(auth + "login", firstCsrf.header(), firstCsrf.token(),
                json.writeValueAsString(java.util.Map.of("email", email, "password", password)));
        assertEquals(200, login.statusCode());
        String authenticated = sessionId();
        try {
            assertFalse(anonymous.equals(authenticated), "Login must rotate the session ID");
            assertNull(sessions.findById(anonymous));
            Session stored = sessions.findById(authenticated);
            assertNotNull(stored);
            assertEquals(Duration.ofSeconds(900), stored.getMaxInactiveInterval());
            assertTtl("dukankhata:session:sessions:" + authenticated, 900);
            SecurityContext context = stored.getAttribute("SPRING_SECURITY_CONTEXT");
            assertNotNull(context);
            assertEquals(new SessionPrincipal(ownerId, email), context.getAuthentication().getPrincipal());

            var list = get(business);
            assertEquals(200, list.statusCode());
            assertEquals(101, json.readTree(list.body()).path("data").get(0).path("id").asLong());
            assertEquals(200, get(business + "/101").statusCode());
            var refreshed = csrf();
            assertTrue(authenticated.equals(sessionId()), "CSRF must reuse the authenticated session");
            assertEquals(200, get(business).statusCode());
            assertEquals(200, get("/api/v1/users/me").statusCode());
            assertEquals(200, get(business).statusCode());
            assertEquals(404, get(business + "/999").statusCode());
            verify(businesses).findByIdAndOwnerId(999L, ownerId);
            verify(businesses).findAllByOwnerIdOrderByCreatedAtDesc(ownerId);

            assertPackageCaches(ownerId);
            assertEquals(200, get(business).statusCode());

            String body = """
                    {"name":"Fixture business","businessType":"Retail"}
                    """;
            assertEquals(403, post(business, refreshed.header(), "invalid", body).statusCode());
            when(businesses.saveAndFlush(any()))
                    .thenAnswer(invocation -> invocation.getArgument(0));
            assertEquals(201, post(business, refreshed.header(), refreshed.token(), body).statusCode());

            String cookie = cookies.getCookieStore().getCookies().getFirst().getValue();
            assertEquals(200, post(auth + "logout", refreshed.header(), refreshed.token(), "").statusCode());
            assertNull(sessions.findById(authenticated));
            assertEquals(401, get(business).statusCode());
            assertEquals(401, getWithCookie(business, cookie).statusCode());
            assertEquals(401, getWithCookie(business, "invalid").statusCode());

            assertExpiredSession(sessions, context, business);
        } finally {
            sessions.deleteById(anonymous);
            sessions.deleteById(authenticated);
        }
    }

    private void assertPackageCaches(long businessId) {
        long ingredientId = 21L;
        long packageId = 31L;
        var fixture = IngredientPackage.builder().id(packageId)
                .businessId(businessId).ingredientId(ingredientId).packageName("Fixture bag").build();
        when(packages.findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(businessId, ingredientId))
                .thenReturn(List.of(fixture));
        when(packages.findByIdAndBusinessIdAndIngredientId(packageId, businessId, ingredientId))
                .thenReturn(Optional.of(fixture));
        var list = packageCache.getAllPackages(businessId, ingredientId);
        var details = packageCache.getPackageById(businessId, ingredientId, packageId);
        assertEquals(List.of(details), list);
        assertEquals(list, packageCache.getAllPackages(businessId, ingredientId));
        assertEquals(details, packageCache.getPackageById(businessId, ingredientId, packageId));
        verify(packages).findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(businessId, ingredientId);
        verify(packages).findByIdAndBusinessIdAndIngredientId(packageId, businessId, ingredientId);
        String scope = "business:" + businessId + ":ingredient:" + ingredientId;
        assertTtl("dukankhata:cache:ingredientPackages::" + scope, 300);
        assertTtl("dukankhata:cache:ingredientPackageDetails::" + scope + ":package:" + packageId, 300);
    }

    private void assertTtl(String key, long expected) {
        Long ttl = redis.getExpire(key);
        assertTrue(ttl != null && ttl <= expected && ttl >= expected - 10,
                "Redis key must have the configured expiration");
    }

    private <S extends Session> void assertExpiredSession(
            SessionRepository<S> repository, SecurityContext context, String path) throws Exception {
        S expired = repository.createSession();
        expired.setAttribute("SPRING_SECURITY_CONTEXT", context);
        expired.setMaxInactiveInterval(Duration.ofSeconds(1));
        repository.save(expired);
        Thread.sleep(Duration.ofMillis(1250));
        String cookie = Base64.getEncoder().encodeToString(expired.getId().getBytes(StandardCharsets.UTF_8));
        assertEquals(401, getWithCookie(path, cookie).statusCode());
    }

    private Csrf csrf() throws Exception {
        var response = get("/api/v1/auth/csrf");
        assertEquals(200, response.statusCode());
        var data = json.readTree(response.body()).path("data");
        return new Csrf(data.path("headerName").asText(), data.path("token").asText());
    }

    private String sessionId() {
        var cookie = cookies.getCookieStore().getCookies().stream()
                .filter(candidate -> candidate.getName().equals("DUKAN_SESSION"))
                .findFirst().orElseThrow();
        return new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getWithCookie(String path, String cookie) throws Exception {
        try (var isolated = HttpClient.newHttpClient()) {
            return isolated.send(request(path).header("Cookie", "DUKAN_SESSION=" + cookie).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
        }
    }

    private HttpResponse<String> post(String path, String header, String token, String body) throws Exception {
        return client.send(request(path).header("Content-Type", "application/json")
                        .header(header, token).POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10));
    }

    private record Csrf(String header, String token) {
    }
}

