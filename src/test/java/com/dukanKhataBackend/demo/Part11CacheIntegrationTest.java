package com.dukanKhataBackend.demo;

import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.modules.business.dto.request.CreateBusinessRequest;
import com.dukanKhataBackend.demo.modules.business.service.BusinessService;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.ingredient.service.IngredientPackageService;
import com.dukanKhataBackend.demo.modules.ingredient.service.IngredientService;
import com.dukanKhataBackend.demo.modules.product.dto.request.CreateProductRequest;
import com.dukanKhataBackend.demo.modules.product.dto.request.UpdateProductRequest;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;
import com.dukanKhataBackend.demo.modules.product.service.ProductService;
import com.dukanKhataBackend.demo.modules.recipe.cache.RecipeCacheService;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.CreateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipeIngredientRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipePreviewRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.UpdateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeIngredientResponse;
import com.dukanKhataBackend.demo.modules.recipe.enums.BatchCalculationMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.MeasurementUnit;
import com.dukanKhataBackend.demo.modules.recipe.enums.ProductionLossMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.RecipeOutputMode;
import com.dukanKhataBackend.demo.modules.recipe.service.RecipeService;
import com.dukanKhataBackend.demo.modules.user.entity.User;
import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;
import com.dukanKhataBackend.demo.modules.user.service.UserService;
import com.dukanKhataBackend.demo.security.SessionPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "RUN_PART11_INTEGRATION", matches = "true")
@org.springframework.test.context.TestPropertySource(locations="classpath:isolated.properties")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:15432/postgres",
        "spring.datasource.username=postgres",
        "spring.datasource.password=",
        "spring.data.redis.host=127.0.0.1",
        "spring.data.redis.port=16379",
        "spring.data.redis.password=",
        "spring.data.redis.ssl.enabled=false",
        "logging.level.org.springframework.security=INFO"
})
class Part11CacheIntegrationTest {
    private static final String PREFIX = "dukankhata:cache:";
    @Autowired IngredientService ingredients;
    @Autowired IngredientPackageService packages;
    @Autowired RecipeService recipes;
    @Autowired RecipeCacheService recipeCache;
    @Autowired ProductService products;
    @Autowired BusinessService businesses;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired UserService userService;

    private Long ownerId;
    private Long businessId;
    private Long ingredientId;
    private Long milkIngredientId;
    private Long waterIngredientId;
    private Long packageId;
    private Long productId;
    private String scope;

    @BeforeEach
    void createIsolatedFixtures() {

        // Create an isolated business owner
        ownerId = newOwner();

        authenticate(ownerId);

        // Create a test business
        businessId = businesses.createBusiness(
                new CreateBusinessRequest(
                        "Cache fixture",
                        "Retail",
                        null,
                        null,
                        null,
                        null
                )
        ).id();

        // Create tea powder
        ingredientId = ingredients.createIngredient(
                businessId,
                new CreateIngredientRequest(
                        "Tea powder",
                        BaseUnit.GRAM
                )
        ).id();

        // Create milk
        milkIngredientId = ingredients.createIngredient(
                businessId,
                new CreateIngredientRequest(
                        "Milk",
                        BaseUnit.ML
                )
        ).id();

        // Create water
        waterIngredientId = ingredients.createIngredient(
                businessId,
                new CreateIngredientRequest(
                        "Water",
                        BaseUnit.ML
                )
        ).id();

        // Create a 50-gram tea powder package
        packageId = packages.createPackage(
                businessId,
                ingredientId,
                new CreateIngredientPackageRequest(
                        "Packet",
                        BigDecimal.valueOf(50)
                )
        ).id();

        // Create a batch-based tea product
        productId = products.createProduct(
                businessId,
                new CreateProductRequest(
                        "Regular tea",
                        ProductTrackingType.BATCH_BASED,
                        "cup",
                        BigDecimal.valueOf(12)
                )
        ).id();

        // Prepare the business-specific cache scope
        scope = "business:" + businessId;
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void realCommitAndRollbackCoverIngredientPackageAndRecipeProxies() {
        assertTrue(AopUtils.isAopProxy(ingredients));
        assertTrue(AopUtils.isAopProxy(packages));
        assertTrue(AopUtils.isAopProxy(recipes));
        assertTrue(AopUtils.isAopProxy(recipeCache));
        long recipeId = recipes.createRecipe(businessId, productId, configuration()).id();
        var lookups = lookups(recipeId);
        lookups.values().forEach(Supplier::get);
        var keys = lookups.keySet().stream().toList();
        List<String> original = keys.stream().map(this::value).toList();
        original.forEach(value -> assertNotNull(value));

        var transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            updateAll();
            assertUncommittedState();
            assertEquals(original, keys.stream().map(this::value).toList());
            status.setRollbackOnly();
        });
        assertEquals("Tea powder", ingredientNameInDatabase());
        assertEquals(0, BigDecimal.valueOf(50).compareTo(packageQuantityInDatabase()));
        assertEquals(1, recipeCountInDatabase());
        assertEquals(original, keys.stream().map(this::value).toList());

        transaction.executeWithoutResult(status -> {
            updateAll();
            assertUncommittedState();
            assertEquals(original, keys.stream().map(this::value).toList());
        });
        keys.forEach(key -> assertNull(value(key), key));
        assertEquals("Updated powder", ingredientNameInDatabase());
        assertEquals(0, BigDecimal.valueOf(60).compareTo(packageQuantityInDatabase()));
        assertEquals(2, recipeCountInDatabase());
        var history = recipes.getRecipeHistory(businessId, productId);
        assertEquals(List.of(2, 1), history.stream().map(response -> response.version()).toList());
        assertEquals(0, new BigDecimal("180").compareTo(history.getFirst().ingredients().getLast().normalizedQuantity()));
        assertEquals(0, new BigDecimal("150").compareTo(history.getLast().ingredients().getLast().normalizedQuantity()));
        lookups.values().forEach(Supplier::get);
        keys.forEach(key -> assertNotNull(value(key), key));
    }

    @Test
    void allSevenCachesRoundTripExpireAndRejectOtherOwners() {
        long recipeId = recipes.createRecipe(businessId, productId, configuration()).id();
        var lookups = lookups(recipeId);

        for (var entry : lookups.entrySet()) {
            String cacheKey = entry.getKey();
            Supplier<?> lookup = entry.getValue();
            assertNull(value(cacheKey), cacheKey);
            Object first = lookup.get();
            String encoded = value(cacheKey);
            assertNotNull(encoded, cacheKey);
            JsonNode cachedJson = json.readTree(encoded);
            assertTrue(cachedJson.isObject() || cachedJson.isArray(), cacheKey);
            Long seconds = redis.getExpire(PREFIX + cacheKey);
            assertTrue(seconds != null && seconds >= 295 && seconds <= 300, cacheKey);
            assertEquals(first, lookup.get(), cacheKey);
            assertEquals(encoded, value(cacheKey), cacheKey);
            assertTrue(redis.expire(PREFIX + cacheKey, Duration.ofMillis(100)));
            awaitExpiration(cacheKey);
            assertEquals(first, lookup.get(), cacheKey);
            assertNotNull(value(cacheKey), cacheKey);
        }

        var before = lookups.keySet().stream().map(this::value).toList();
        authenticate(newOwner());
        lookups.values().forEach(lookup -> assertThrows(ResourceNotFoundException.class, lookup::get));
        assertEquals(before, lookups.keySet().stream().map(this::value).toList());
        Long otherBusiness = businesses.createBusiness(new CreateBusinessRequest("Other fixture", "Retail",
                null, null, null, null)).id();
        assertTrue(ingredients.getAllIngredients(otherBusiness, null).isEmpty());
        assertEquals("[]", value("ingredients::business:" + otherBusiness));
        assertEquals(before, lookups.keySet().stream().map(this::value).toList());

        authenticate(ownerId);
        var recipe = recipes.getRecipeById(businessId, productId, recipeId);
        assertInstanceOf(RecipeIngredientResponse.class, recipe.ingredients().getFirst());
        assertEquals(61, recipe.servingsPerBatch());
        assertEquals(0, new BigDecimal("35").compareTo(recipe.remainingVolumeMl()));
        assertEquals(0, new BigDecimal("732").compareTo(recipe.estimatedRevenuePerBatch()));
        assertEquals(122L, recipes.previewRecipe(businessId, productId,
                new RecipePreviewRequest(configuration(), 2)).totalServings());
        assertEquals(businesses.getAllBusinesses(), businesses.getAllBusinesses());
        assertEquals(products.getProductById(businessId, productId), products.getProductById(businessId, productId));
        assertEquals(userService.getCurrentUser(), userService.getCurrentUser());
    }

    @Test
    void productMetadataUpdateEvictsOnlyItsRecipeViews() {
        long recipeId = recipes.createRecipe(businessId, productId, configuration()).id();
        lookups(recipeId).values().forEach(Supplier::get);
        long secondProductId = products.createProduct(businessId, new CreateProductRequest("Gul tea",
                ProductTrackingType.BATCH_BASED, "cup", BigDecimal.valueOf(15))).id();
        long secondRecipeId = recipes.createRecipe(businessId, secondProductId, configuration()).id();
        recipes.getRecipeById(businessId, secondProductId, secondRecipeId);
        String otherKey = "recipeDetails::" + scope + ":product:" + secondProductId + ":recipe:" + secondRecipeId;
        String otherValue = value(otherKey);
        assertNotNull(otherValue);

        products.updateProduct(businessId, productId, new UpdateProductRequest("Tea renamed", "glass", BigDecimal.valueOf(14)));

        assertNull(value("activeRecipes::" + productScope()));
        assertNull(value("recipeHistory::" + productScope()));
        assertNull(value("recipeDetails::" + productScope() + ":recipe:" + recipeId));
        assertEquals(otherValue, value(otherKey));
        var refreshed = recipes.getRecipeById(businessId, productId, recipeId);
        assertEquals("Tea renamed", refreshed.productName());
        assertEquals("glass", refreshed.sellingUnit());
        assertEquals(new BigDecimal("854.00"), refreshed.estimatedRevenuePerBatch());
        assertEquals(0, new BigDecimal("150").compareTo(refreshed.ingredients().getLast().normalizedQuantity()));
    }

    private Map<String, Supplier<?>> lookups(long recipeId) {
        String ingredient = scope + ":ingredient:" + ingredientId;
        String product = productScope();
        return Map.of(
                "ingredients::" + scope, () -> ingredients.getAllIngredients(businessId, null),
                "ingredientDetails::" + ingredient, () -> ingredients.getIngredientById(businessId, ingredientId),
                "ingredientPackages::" + ingredient, () -> packages.getAllPackages(businessId, ingredientId, null),
                "ingredientPackageDetails::" + ingredient + ":package:" + packageId,
                () -> packages.getPackageById(businessId, ingredientId, packageId),
                "activeRecipes::" + product, () -> recipes.getActiveRecipe(businessId, productId),
                "recipeHistory::" + product, () -> recipes.getRecipeHistory(businessId, productId),
                "recipeDetails::" + product + ":recipe:" + recipeId, () -> recipes.getRecipeById(businessId, productId, recipeId));
    }

    private void updateAll() {
        ingredients.updateIngredient(businessId, ingredientId, new UpdateIngredientRequest("Updated powder"));
        packages.updatePackage(businessId, ingredientId, packageId,
                new UpdateIngredientPackageRequest("Updated packet", BigDecimal.valueOf(60)));
        recipes.updateRecipe(businessId, productId, new UpdateRecipeRequest(1, configuration()));
    }

    private void assertUncommittedState() {
        assertEquals("Updated powder", ingredientNameInDatabase());
        assertEquals(0, BigDecimal.valueOf(60).compareTo(packageQuantityInDatabase()));
        assertEquals(2, recipeCountInDatabase());
    }
    private String ingredientNameInDatabase() {

        return jdbc.queryForObject(
                "SELECT name FROM dukan_khata.ingredients WHERE id = ?",
                String.class,
                ingredientId
        );
    }

    private BigDecimal packageQuantityInDatabase() {

        return jdbc.queryForObject(
                """
                SELECT quantity_per_package
                FROM dukan_khata.ingredient_packages
                WHERE id = ?
                """,
                BigDecimal.class,
                packageId
        );
    }

    private Integer recipeCountInDatabase() {

        return jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM dukan_khata.product_recipes
                WHERE product_id = ?
                """,
                Integer.class,
                productId
        );
    }

    private CreateRecipeRequest configuration() {

        return new CreateRecipeRequest(

                "jar",

                RecipeOutputMode.VOLUME_BASED,

                ProductionLossMode.NONE,

                // Total liquid input: 4000 ml
                BigDecimal.valueOf(4000),

                null,

                null,

                null,

                // Each cup contains 65 ml
                BigDecimal.valueOf(65),

                null,

                BatchCalculationMode.INDIVIDUAL_BATCH,

                List.of(

                        // Milk: 3000 ml
                        new RecipeIngredientRequest(
                                milkIngredientId,
                                null,
                                BigDecimal.valueOf(3),
                                MeasurementUnit.LITRE
                        ),

                        // Water: 1000 ml
                        new RecipeIngredientRequest(
                                waterIngredientId,
                                null,
                                BigDecimal.valueOf(1),
                                MeasurementUnit.LITRE
                        ),

                        // Tea powder: 3 packets
                        new RecipeIngredientRequest(
                                ingredientId,
                                packageId,
                                BigDecimal.valueOf(3),
                                MeasurementUnit.PACKAGE
                        )
                )
        );
    }
    private long newOwner() {
        var unique = UUID.randomUUID().toString();
        return users.saveAndFlush(User.builder().name("Cache fixture").email(unique + "@example.test")
                .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString())).build()).getId();
    }

    private void authenticate(Long id) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionPrincipal(id, "fixture@example.test"), null, List.of()));
        SecurityContextHolder.setContext(context);
    }

    private String productScope() {
        return scope + ":product:" + productId;
    }

    private String value(String key) {
        return redis.opsForValue().get(PREFIX + key);
    }

    private void awaitExpiration(String key) {
        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (value(key) != null && System.nanoTime() < deadline) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                fail(exception);
            }
        }
        assertNull(value(key), key);
    }
}
