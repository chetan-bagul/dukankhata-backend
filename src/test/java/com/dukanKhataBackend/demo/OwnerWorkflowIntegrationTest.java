package com.dukanKhataBackend.demo;

import com.dukanKhataBackend.demo.security.AuthRateLimiter;
import com.dukanKhataBackend.demo.modules.operations.LedgerStore;
import com.dukanKhataBackend.demo.modules.auth.service.AuthService;
import com.dukanKhataBackend.demo.modules.auth.dto.request.RegisterRequest;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestPropertySource;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="RUN_BACKEND_INTEGRATION", matches="true")
@TestPropertySource(locations="classpath:isolated.properties")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class OwnerWorkflowIntegrationTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired LedgerStore db;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    org.springframework.security.crypto.password.PasswordEncoder encoder;
    @Autowired StringRedisTemplate redis;
    private final String email = UUID.randomUUID() + "@example.test";
    private final String password = UUID.randomUUID().toString();
    private static final String ME = "/users/me";
    private static final String PASSWORD = ME + "/password";

    private class Browser implements AutoCloseable {
        final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        String token;
        HttpResponse<String> send(String path, String method, Object body) throws Exception {
            var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                    .timeout(Duration.ofSeconds(15));
            if (body != null) {
                req.header("Content-Type", "application/json");
                if (token != null) req.header("X-CSRF-TOKEN", token);
                req.method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            }
            return client.send(req.build(), HttpResponse.BodyHandlers.ofString());
        }
        JsonNode call(String path, String method, Object body, int expected) throws Exception {
            var response = send(path, method, body);
            assertEquals(expected, response.statusCode(), method + " " + path);
            return json.readTree(response.body()).path("data");
        }
        void csrf() throws Exception {
            token = call("/auth/csrf","GET",null,200).path("token").asText();
        }
        void register() throws Exception {
            csrf();
            call("/auth/register","POST",Map.of("email",email,"password",password,"name","Test Owner"),201);
        }
        void login(String credential,int status) throws Exception {
            csrf();
            var data = call("/auth/login","POST",Map.of("email",email,"password",credential),status);
            if (status == 200) {
                assertEquals(900,data.path("sessionTimeout").asInt());
                csrf();
            }
        }
        public void close() { client.close(); }
    }

    @Autowired AuthService registration;
    @Autowired jakarta.persistence.EntityManagerFactory entityManagerFactory;
    @Autowired javax.sql.DataSource dataSource;

    @Test void sixRegistrationsReachHashingWithoutHoldingDatabaseResources() throws Exception {
        // Six independent calls exceed the five available database connections.
        // If each retained a connection until BCrypt finished, the barrier would break.
        var gate = new CyclicBarrier(6);
        org.mockito.Mockito.doAnswer(invocation -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
            assertFalse(TransactionSynchronizationManager.hasResource(entityManagerFactory));
            assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
            gate.await(10, TimeUnit.SECONDS);
            return invocation.callRealMethod();
        }).when(encoder).encode(password);

        try (var workers = Executors.newFixedThreadPool(6)) {
            List<Future<Long>> results = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                var request = RegisterRequest.builder().name("Pool test")
                        .email(UUID.randomUUID() + "@example.test").password(password).build();
                results.add(workers.submit(() -> registration.register(request).id()));
            }
            var ids = new HashSet<Long>();
            for (var result : results) {
                Long id = result.get(20, TimeUnit.SECONDS);
                assertNotNull(id);
                assertTrue(ids.add(id), "Each registration must create a distinct account");
            }
        }
    }

    @Test void registrationHashesOutsideTransactionAndOnlyOneConcurrentInsertWins() throws Exception {
        // Block both requests after their existence checks so both attempt the insert.
        var gate = new java.util.concurrent.CyclicBarrier(2);
        var hashed = new java.util.concurrent.atomic.AtomicInteger();
        var inTransaction = new java.util.concurrent.atomic.AtomicBoolean();
        org.mockito.Mockito.doAnswer(invocation -> {
            if (org.springframework.transaction.support.TransactionSynchronizationManager
                    .isActualTransactionActive()) {
                inTransaction.set(true);
            }
            hashed.incrementAndGet();
            gate.await(8, java.util.concurrent.TimeUnit.SECONDS);
            return invocation.callRealMethod();
        }).when(encoder).encode(password);

        try (var first = new Browser(); var second = new Browser();
                var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            first.csrf();
            second.csrf();
            var a = pool.submit(() -> first.send("/auth/register", "POST",
                    Map.of("name","First Owner","email",email,"password",password)).statusCode());
            var b = pool.submit(() -> second.send("/auth/register", "POST",
                    Map.of("name","Second Owner","email",email.toUpperCase(Locale.ROOT),
                            "password",password)).statusCode());
            var statuses = java.util.stream.Stream.of(a.get(), b.get()).sorted().toList();
            assertEquals(2, hashed.get());
            assertFalse(inTransaction.get(), "BCrypt ran inside a transaction");
            assertEquals(List.of(201,409), statuses);
            assertEquals(1L, db.number("SELECT count(*) FROM dukan_khata.users WHERE email=?",email));
            first.login(password,200);
        }
    }

    @Test void existingEmailSkipsHashing() throws Exception {
        try (var browser = new Browser()) {
            browser.register();
            String unused = UUID.randomUUID().toString();
            browser.call("/auth/register","POST",Map.of("email",email.toUpperCase(Locale.ROOT),
                    "name","Duplicate","password",unused),409);
            org.mockito.Mockito.verify(encoder,org.mockito.Mockito.never()).encode(unused);
        }
    }

    @Test void registrationAndChangeApplyTheSameNewPasswordPolicy() throws Exception {
        try (var browser = new Browser()) {
            browser.csrf();
            for (String invalid : List.of("ab".repeat(3)+"c", "अआ".repeat(12)+"अ", "Password12345678")) {
                var errors = browser.call("/auth/register","POST",
                        Map.of("email",email,"name","Test Owner","password",invalid),400);
                assertFalse(errors.path("password").asText().isBlank());
            }
            String initial = "ab".repeat(4);
            browser.call("/auth/register","POST",
                    Map.of("email",email,"name","Test Owner","password",initial),201);
            browser.login(initial,200);
            for (String invalid : List.of("ab".repeat(3)+"c", "अआ".repeat(12)+"अ", "Password12345678")) {
                var errors = browser.call(PASSWORD,"PUT",
                        Map.of("currentPassword",initial,"newPassword",invalid),400);
                assertFalse(errors.path("newPassword").asText().isBlank());
            }
            String next = "अआ".repeat(4);
            browser.call(PASSWORD,"PUT",Map.of("currentPassword",initial,"newPassword",next),200);
            browser.login(next,200);
        }
    }

    @Test void existingShortPasswordStillWorksUntilChanged() throws Exception {
        try (var browser = new Browser()) {
            browser.register();
            String legacy = "old-pass";
            db.write("UPDATE dukan_khata.users SET password_hash=? WHERE email=?",
                    encoder.encode(legacy),email);
            browser.login(legacy,200);
            browser.call(PASSWORD,"PUT",Map.of("currentPassword",legacy,"newPassword",password),200);
            browser.login(legacy,401);
            browser.login(password,200);
        }
    }

    @Test void passwordChangeRequiresCsrfAndCurrentPasswordAndRevokesBothDevices() throws Exception {
        try (var first = new Browser(); var second = new Browser()) {
            first.register();
            first.login(password,200);
            second.login(password,200);
            var next = UUID.randomUUID().toString();
            var payload = Map.of("currentPassword",password,"newPassword",next);
            first.token = null;
            first.call(PASSWORD,"PUT",payload,403);
            first.csrf();
            first.call(PASSWORD,"PUT",Map.of("currentPassword","wrong","newPassword",next),400);
            first.call(PASSWORD,"PUT",Map.of("currentPassword",password,"newPassword",password),400);
            first.call(PASSWORD,"PUT",Map.of("currentPassword",password,"newPassword","अ".repeat(25)),400);
            assertEquals(200,second.send(ME,"GET",null).statusCode());
            first.call(PASSWORD,"PUT",payload,200);
            assertEquals(401,first.send(ME,"GET",null).statusCode());
            assertEquals(401,second.send(ME,"GET",null).statusCode());
            first.login(password,401);
            first.login(next,200);
            assertEquals("900", first.send(ME,"GET",null).headers().firstValue("X-Session-Timeout").orElseThrow());
        }
    }

    @Test void demotedOwnerAndNewStaffLoginAreDenied() throws Exception {
        try (var browser = new Browser()) {
            browser.register();
            browser.login(password,200);
            db.write("UPDATE dukan_khata.users SET role='STAFF' WHERE email=?",email);
            browser.call("/businesses","GET",null,403);
            browser.login(password,403);
            browser.call(ME,"GET",null,401);
        }
    }

    @Test void secondOwnerCannotReadOrModifyFirstOwnersShop() throws Exception {
        try (var first = new Browser(); var other = new Browser()) {
            first.register();
            first.login(password,200);
            long id = first.call("/businesses","POST",Map.of("name","Private","businessType","Tea"),201)
                    .path("id").asLong();
            String path = "/businesses/" + id;
            first.call(path,"GET",null,200);
            String another = UUID.randomUUID()+"@example.test";
            other.csrf();
            other.call("/auth/register","POST",Map.of("email",another,"password",password,"name","Other"),201);
            other.call("/auth/login","POST",Map.of("email",another,"password",password),200);
            other.csrf();
            other.call(path,"GET",null,404);
            other.call(path+"/expenses/categories","GET",null,404);
            other.call(path+"/expenses/categories","POST",Map.of("name","Other"),404);
            assertEquals(9,first.call(path+"/expenses/categories","GET",null,200).size());
        }
    }

    @Test void blockedOwnerHasNoUsableSession() throws Exception {
        try (var browser = new Browser()) {
            browser.register();
            browser.login(password,200);
            db.write("UPDATE dukan_khata.users SET status='BLOCKED' WHERE email=?",email);
            browser.call(ME,"GET",null,401);
            browser.login(password,401);
        }
    }

    @Test void normalizedLoginLimitReturnsRetryAfterWithoutAffectingRegistration() throws Exception {
        try (var browser = new Browser()) {
            browser.csrf();
            for(int i=0;i<5;i++) {
                browser.call("/auth/login","POST",Map.of("email",email,"password",password),401);
            }
            var response = browser.send("/auth/login","POST",
                    Map.of("email",email.toUpperCase(Locale.ROOT),"password",password));
            assertEquals(429,response.statusCode());
            assertTrue(response.headers().firstValueAsLong("Retry-After").orElseThrow()>0);
            browser.register();
        }
    }

    @Test void sharedSourceLimitAndAutomaticExpiry() throws Exception {
        var limits = new AuthRateLimiter(redis,1,3,1);
        String unique = UUID.randomUUID().toString();
        limits.check("register",email,unique);
        assertThrows(AuthRateLimiter.Limited.class, () -> limits.check("register","other",unique));
        Thread.sleep(1150);
        limits.check("register",email,unique);
    }

    @Test void categoryReadDoesNotReseedAndStaleUpdatePreservesFirstSave() throws Exception {
        try (var browser = new Browser()) {
            browser.register();
            browser.login(password,200);
            long shop = browser.call("/businesses","POST",Map.of("name","Tea","businessType","Tea"),201)
                    .path("id").asLong();
            String path="/businesses/"+shop+"/expenses";
            String count="SELECT count(*) FROM dukan_khata.expense_categories WHERE business_id=?";
            assertEquals(9,db.number(count,shop));
            db.write("DELETE FROM dukan_khata.expense_categories WHERE business_id=? AND code='SALARY'",shop);
            var categories=browser.call(path+"/categories","GET",null,200);
            assertEquals(8,categories.size());
            assertEquals(8,db.number(count,shop));
            var body=new HashMap<String,Object>();
            body.put("requestId",UUID.randomUUID());
            body.put("categoryId",db.number("SELECT id FROM dukan_khata.expense_categories WHERE business_id=? AND code='RENT'",shop));
            body.put("name","Rent");
            body.put("expenseDate","2026-01-01");
            body.put("amountPaise",5000);
            var expense=browser.call(path,"POST",body,200);
            assertEquals(0,expense.path("version").asLong(-1));
            String item=path+"/"+expense.path("id").asLong();
            body.put("amountPaise",5500);
            browser.call(item,"PUT",body,400);
            body.put("expectedVersion",0);
            assertEquals(1,browser.call(item,"PUT",body,200).path("version").asLong());
            // Lost reply: one replay returns the saved resource without another version bump.
            assertEquals(1,browser.call(item,"PUT",body,200).path("version").asLong());
            body.put("amountPaise",6000);
            browser.call(item,"PUT",body,409);
            assertEquals(5500,browser.call(item,"GET",null,200).path("amountPaise").asLong());
            browser.call(item+"/payments","POST",Map.of("requestId",UUID.randomUUID(),"amountPaise",100,
                    "paymentDate","2026-01-01","paymentMethod","CASH"),200);
            body.put("requestId", UUID.randomUUID());
            body.put("expectedVersion",1);
            browser.call(item,"PUT",body,409);
            body.remove("expectedVersion");
            body.put("version",2);
            browser.call(item,"PUT",body,200);
        }
    }
}
