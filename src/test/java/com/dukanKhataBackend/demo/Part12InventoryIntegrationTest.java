package com.dukanKhataBackend.demo;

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
@SpringBootTest(properties = {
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
}
