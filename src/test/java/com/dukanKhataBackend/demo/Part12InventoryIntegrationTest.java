package com.dukanKhataBackend.demo;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientRequest;
import com.dukanKhataBackend.demo.modules.product.dto.request.UpdateProductRequest;
import com.dukanKhataBackend.demo.modules.inventory.cache.InventoryCacheKey;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.modules.business.dto.request.CreateBusinessRequest;
import com.dukanKhataBackend.demo.modules.business.service.BusinessService;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.ingredient.service.IngredientService;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.*;
import com.dukanKhataBackend.demo.modules.inventory.enums.*;
import com.dukanKhataBackend.demo.modules.inventory.service.InventoryService;
import com.dukanKhataBackend.demo.modules.product.dto.request.CreateProductRequest;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;
import com.dukanKhataBackend.demo.modules.product.service.ProductService;
import com.dukanKhataBackend.demo.modules.user.entity.User;
import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;
import com.dukanKhataBackend.demo.security.SessionPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Run ONLY against disposable local PostgreSQL and Redis containers.
 * Fixture users and businesses remain in that disposable database.
 * No Supabase or production connection is required.
 */
@EnabledIfEnvironmentVariable(named = "RUN_PART12_INTEGRATION", matches = "true")
@org.springframework.test.context.TestPropertySource(locations="classpath:isolated.properties")
@SpringBootTest(properties = {
        "app.inventory.cache.reads-enabled=true",
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:15432/postgres",
        "spring.datasource.username=postgres",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.data.redis.host=127.0.0.1",
        "spring.data.redis.port=16379",
        "spring.data.redis.password=",
        "spring.data.redis.ssl.enabled=false"
})
class Part12InventoryIntegrationTest {

    @Autowired InventoryService inventory;
    @Autowired BusinessService businesses;
    @Autowired IngredientService ingredients;
    @Autowired ProductService products;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired PlatformTransactionManager transactionManager;

    private Long ownerId;
    private Long businessId;
    private Long ingredientId;

    @BeforeEach
    void fixture() {
        ownerId = newOwner();
        authenticate(ownerId);
        businessId = businesses.createBusiness(new CreateBusinessRequest(
                "Inventory fixture", "Retail", null, null, null, null)).id();
        ingredientId = ingredients.createIngredient(businessId,
                new CreateIngredientRequest("Milk", BaseUnit.ML)).id();
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void lifecycleSummaryAndHistoryAreConsistent() {
        var item = initialize("5000", "300", "1000");
        assertAmount("5000", item.currentQuantity());
        assertEquals(1, inventory.getStockMovements(businessId, null).totalElements());

        inventory.recordStockLoss(businessId, item.id(),
                new StockLossRequest(StockMovementType.WASTAGE, number("4500"), null, "Spillage"));

        var summary = inventory.getInventorySummary(businessId);
        assertEquals(1, summary.totalInventoryItems());
        assertEquals(1, summary.lowStockItems());
        assertAmount("30", summary.totalInventoryValue());

        assertEquals(1, inventory.getLowStockItems(businessId,
                new InventoryFilterRequest(InventoryItemType.INGREDIENT, true,
                        false, 0, 1, "currentQuantity", "ASC")).totalElements());

        inventory.updateIngredientTracking(businessId, ingredientId,
                new UpdateIngredientTrackingRequest(false, null, null, null));
        assertEquals(0, inventory.getInventorySummary(businessId).totalInventoryItems());
        assertEquals(0, inventory.getLowStockItems(businessId, null).totalElements());
        assertEquals(1, inventory.getInventory(businessId, null).totalElements());

        inventory.updateIngredientTracking(businessId, ingredientId,
                new UpdateIngredientTrackingRequest(true,
                        new OpeningStockRequest(number("1000"), number("60"), null),
                        null, "Physical count"));

        assertAmount("1000", inventory.getInventoryItem(businessId, item.id()).currentQuantity());
        assertEquals(3, inventory.getStockMovements(businessId, null).totalElements());
        assertEquals(1, inventory.getStockMovements(businessId,
                new StockMovementFilterRequest(item.id(), StockMovementType.OPENING_STOCK,
                        null, null, 0, 10)).totalElements());

        // Quantity products count; archived products do not count.
        Long cookie = products.createProduct(businessId, new CreateProductRequest(
                "Cookies", ProductTrackingType.QUANTITY_BASED, "piece", number("6"))).id();
        inventory.initializeInventory(businessId, new InitializeInventoryRequest(
                InventoryItemType.PRODUCT, null, cookie,
                new OpeningStockRequest(number("10"), number("40"), null), number("2")));
        assertEquals(2, inventory.getInventorySummary(businessId).totalInventoryItems());
        products.archiveProduct(businessId, cookie);
        assertEquals(1, inventory.getInventorySummary(businessId).totalInventoryItems());
    }

    @Test
    void rollbackRevertsBothBalanceAndMovement() {
        var item = initialize("100", "6", "10");
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            inventory.adjustStock(businessId, item.id(),
                    new StockAdjustmentRequest(StockMovementType.ADJUSTMENT_OUT,
                            number("10"), null, "Rollback test"));
            status.setRollbackOnly();
        });

        assertAmount("100", inventory.getInventoryItem(businessId, item.id()).currentQuantity());
        assertEquals(1, inventory.getStockMovements(businessId, null).totalElements());
    }

    @Test
    void twoConcurrentDeductionsCannotOverdrawStock() throws Exception {
        var item = initialize("10", "1", "0");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Boolean> deduct = () -> {
            authenticate(ownerId);
            try {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent test did not start");
                }
                inventory.adjustStock(businessId, item.id(),
                        new StockAdjustmentRequest(StockMovementType.ADJUSTMENT_OUT,
                                number("7"), null, "Concurrent stock count"));
                return true;
            } catch (BusinessException exception) {
                if (!exception.getMessage().startsWith("Insufficient stock")) {
                    throw exception;
                }
                return false;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };

        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(deduct);
            var second = executor.submit(deduct);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            boolean firstSucceeded = first.get(30, TimeUnit.SECONDS);
            boolean secondSucceeded = second.get(30, TimeUnit.SECONDS);
            assertNotEquals(firstSucceeded, secondSucceeded);
        } finally {
            executor.shutdownNow();
        }

        assertAmount("3", inventory.getInventoryItem(businessId, item.id()).currentQuantity());
        assertEquals(2, inventory.getStockMovements(businessId, null).totalElements());
    }

    @Test
    void otherBusinessOwnerCannotReadOrModifyInventory() {
        var item = initialize("10", "1", "0");
        warmInventory(item.id());
        authenticate(newOwner());

        assertThrows(ResourceNotFoundException.class,
                () -> inventory.getInventoryItem(businessId, item.id()));
        assertThrows(ResourceNotFoundException.class,
                () -> inventory.adjustStock(businessId, item.id(),
                        new StockAdjustmentRequest(StockMovementType.ADJUSTMENT_OUT,
                                number("1"), null, "Unauthorized")));
        assertThrows(ResourceNotFoundException.class,
                () -> inventory.getStockMovements(businessId, null));
    }

    private com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryItemResponse
    initialize(String quantity, String cost, String minimum) {
        return inventory.initializeInventory(businessId, new InitializeInventoryRequest(
                InventoryItemType.INGREDIENT, ingredientId, null,
                new OpeningStockRequest(number(quantity), number(cost), null), number(minimum)));
    }

    private Long newOwner() {
        return users.saveAndFlush(User.builder()
                .name("Inventory fixture")
                .email(UUID.randomUUID() + "@example.test")
                .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString()))
                .build()).getId();
    }

    private void authenticate(Long id) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionPrincipal(id, "fixture@example.test"), null, List.of()));
        SecurityContextHolder.setContext(context);
    }

    private static BigDecimal number(String value) {
        return new BigDecimal(value);
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, number(expected).compareTo(actual));
    }

    @Autowired StringRedisTemplate redis;
    @Autowired com.dukanKhataBackend.demo.modules.inventory.cache.InventoryGeneration generation;
    private static final String PREFIX = "dukankhata:cache:inventory-";

    private void assertPriorGenerationUnreachable(List<String> keys) {
        String current = ":g:" + generation.current(businessId);
        keys.forEach(key -> assertFalse(key.endsWith(current), key));
    }

    private List<String> warmInventory(Long id) {
        var all = new InventoryFilterRequest(null, false, false, 0, 10, "id", "ASC");
        var low = new InventoryFilterRequest(null, true, false, 0, 10, "id", "ASC");
        inventory.getInventoryItem(businessId, id);
        inventory.getInventorySummary(businessId);
        inventory.getInventory(businessId, all);
        inventory.getLowStockItems(businessId, low);
        String suffix = ":g:" + generation.current(businessId);
        List<String> keys = List.of(
                PREFIX + "item::" + InventoryCacheKey.item(businessId, id) + suffix,
                PREFIX + "summary::" + InventoryCacheKey.summary(businessId) + suffix,
                PREFIX + "list::" + InventoryCacheKey.list(businessId, all) + suffix,
                PREFIX + "low-stock::" + InventoryCacheKey.list(businessId, low) + suffix);
        for (int i = 0; i < keys.size(); i++) {
            long ttl = redis.getExpire(keys.get(i));
            assertTrue(ttl > 0 && ttl <= (i < 2 ? 60 : 30), keys.get(i) + " ttl=" + ttl);
        }
        // A second page read exercises the generic Redis deserializer.
        assertEquals(id, inventory.getInventory(businessId, all).content().getFirst().id());
        return keys;
    }

    @Test
    void ingredientChangesRefreshAllFourRegionsAndPreserveAnotherBusiness() {
        Long id = initialize("5", "1", "10").id();
        var keys = warmInventory(id);
        String other = PREFIX + "item::business:" + businessId + "0:item:" + id;
        redis.opsForValue().set(other, "sentinel", java.time.Duration.ofSeconds(60));
        try {
            ingredients.updateIngredient(businessId, ingredientId, new UpdateIngredientRequest("Fresh milk"));
            assertPriorGenerationUnreachable(keys);
            assertEquals("sentinel", redis.opsForValue().get(other));
            assertEquals("Fresh milk", inventory.getInventoryItem(businessId, id).itemName());
            assertEquals("Fresh milk", inventory.getLowStockItems(businessId, null).content().getFirst().itemName());
            ingredients.archiveIngredient(businessId, ingredientId);
            assertFalse(inventory.getInventoryItem(businessId, id).active());
            assertEquals(0, inventory.getInventorySummary(businessId).totalInventoryItems());
            ingredients.restoreIngredient(businessId, ingredientId);
            assertTrue(inventory.getInventoryItem(businessId, id).active());
            assertEquals(1, inventory.getInventorySummary(businessId).totalInventoryItems());
        } finally {
            redis.delete(other);
        }
    }

    @Test
    void productRenameArchiveAndRestoreRefreshInventory() {
        Long product = products.createProduct(businessId, new CreateProductRequest(
                "Cookies", ProductTrackingType.QUANTITY_BASED, "piece", number("6"))).id();
        Long id = inventory.initializeInventory(businessId, new InitializeInventoryRequest(
                InventoryItemType.PRODUCT, null, product,
                new OpeningStockRequest(number("4"), number("12"), null), number("5"))).id();
        var keys = warmInventory(id);
        products.updateProduct(businessId, product, new UpdateProductRequest("Biscuit", "piece", number("6")));
        assertPriorGenerationUnreachable(keys);
        assertEquals("Biscuit", inventory.getInventoryItem(businessId, id).itemName());
        products.archiveProduct(businessId, product);
        assertEquals(0, inventory.getInventorySummary(businessId).totalInventoryItems());
        assertFalse(inventory.getInventoryItem(businessId, id).active());
        products.restoreProduct(businessId, product);
        assertTrue(inventory.getInventoryItem(businessId, id).active());
        assertEquals(1, inventory.getInventorySummary(businessId).totalInventoryItems());
    }

    @Test
    void rollbackKeepsWarmValuesAndCommittedAdjustmentRefreshesQuantity() {
        Long id = initialize("5", "1", "10").id();
        var keys = warmInventory(id);
        long originalGeneration = generation.current(businessId);
        var change = new StockAdjustmentRequest(StockMovementType.ADJUSTMENT_IN, number("8"), null, "Count");
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            inventory.adjustStock(businessId, id, change);
            assertAmount("13", inventory.getInventoryItem(businessId, id).currentQuantity());
            keys.forEach(key -> assertTrue(redis.hasKey(key)));
            status.setRollbackOnly();
        });
        keys.forEach(key -> assertTrue(redis.hasKey(key)));
        assertEquals(originalGeneration, generation.current(businessId));
        assertAmount("5", inventory.getInventoryItem(businessId, id).currentQuantity());
        inventory.adjustStock(businessId, id, change);
        assertPriorGenerationUnreachable(keys);
        assertAmount("13", inventory.getInventoryItem(businessId, id).currentQuantity());
        assertEquals(0, inventory.getLowStockItems(businessId, null).totalElements());
    }
}
