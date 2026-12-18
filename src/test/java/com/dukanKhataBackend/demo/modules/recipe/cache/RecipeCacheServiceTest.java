
package com.dukanKhataBackend.demo.modules.recipe.cache;

import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.product.entity.Product;

import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeIngredientResponse;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;

import com.dukanKhataBackend.demo.modules.recipe.entity.ProductRecipe;
import com.dukanKhataBackend.demo.modules.recipe.entity.RecipeIngredient;

import com.dukanKhataBackend.demo.modules.recipe.enums.RecipeOutputMode;

import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeIngredientMapper;
import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeMapper;

import com.dukanKhataBackend.demo.modules.recipe.repository.ProductRecipeRepository;
import com.dukanKhataBackend.demo.modules.recipe.repository.RecipeIngredientRepository;

import org.junit.jupiter.api.Test;

import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;

import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RecipeCacheServiceTest {

    private static final Long BUSINESS_ID = 1L;
    private static final Long PRODUCT_ID = 2L;
    private static final Long RECIPE_ID = 5L;

    private final ProductRecipeRepository recipes =
            mock(ProductRecipeRepository.class);

    private final RecipeIngredientRepository ingredients =
            mock(RecipeIngredientRepository.class);

    private final RecipeCacheService cache =
            new RecipeCacheService(
                    recipes,
                    ingredients,
                    new RecipeMapper(new RecipeIngredientMapper())
            );


    // -------------------------------------------------
    // Reusable test fixtures
    // -------------------------------------------------

    private Product createProduct() {

        return Product.builder()
                .id(PRODUCT_ID)
                .name("Tea")
                .sellingPrice(new BigDecimal("12.00"))
                .build();
    }

    private ProductRecipe createRecipe() {

        return ProductRecipe.builder()
                .id(RECIPE_ID)
                .businessId(BUSINESS_ID)
                .productId(PRODUCT_ID)
                .version(1)
                .servingsPerBatch(61)
                .build();
    }

    private RecipeIngredient createIngredient() {

        return RecipeIngredient.builder()
                .recipeId(RECIPE_ID)
                .normalizedQuantity(
                        new BigDecimal("150.000")
                )
                .build();
    }


    // -------------------------------------------------
    // Test 1: Active recipe retrieval
    // -------------------------------------------------

    @Test
    void shouldReturnActiveRecipe() {

        // Arrange

        Product product = createProduct();

        ProductRecipe recipe = createRecipe();

        RecipeIngredient ingredient = createIngredient();

        when(recipes.findByBusinessIdAndProductIdAndActiveTrue(
                BUSINESS_ID,
                PRODUCT_ID
        )).thenReturn(Optional.of(recipe));

        when(ingredients.findAllByBusinessIdAndRecipeIdOrderByIdAsc(
                BUSINESS_ID,
                RECIPE_ID
        )).thenReturn(List.of(ingredient));

        // Act

        RecipeResponse response = cache.getActiveRecipe(
                BUSINESS_ID,
                PRODUCT_ID,
                product
        );

        // Assert

        assertNotNull(response);

        assertEquals(RECIPE_ID, response.id());

        assertEquals(1, response.version());

        assertEquals(
                new BigDecimal("732.00"),
                response.estimatedRevenuePerBatch()
        );

        assertEquals(1, response.ingredients().size());

        assertEquals(
                new BigDecimal("150.000"),
                response.ingredients()
                        .getFirst()
                        .normalizedQuantity()
        );

        verify(recipes)
                .findByBusinessIdAndProductIdAndActiveTrue(
                        BUSINESS_ID,
                        PRODUCT_ID
                );

        verify(ingredients)
                .findAllByBusinessIdAndRecipeIdOrderByIdAsc(
                        BUSINESS_ID,
                        RECIPE_ID
                );
    }


    // -------------------------------------------------
    // Test 2: Missing active recipe
    // -------------------------------------------------

    @Test
    void shouldThrowExceptionWhenActiveRecipeIsMissing() {

        // Arrange

        Product product = createProduct();

        when(recipes.findByBusinessIdAndProductIdAndActiveTrue(
                BUSINESS_ID,
                PRODUCT_ID
        )).thenReturn(Optional.empty());

        // Act and Assert

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> cache.getActiveRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        product
                )
        );

        assertEquals(
                "Active recipe not found",
                exception.getMessage()
        );

        verifyNoInteractions(ingredients);
    }


    // -------------------------------------------------
    // Test 3: Recipe detail retrieval
    // -------------------------------------------------

    @Test
    void shouldReturnRecipeById() {

        // Arrange

        Product product = createProduct();

        ProductRecipe recipe = createRecipe();

        RecipeIngredient ingredient = createIngredient();

        when(recipes.findByIdAndBusinessIdAndProductId(
                RECIPE_ID,
                BUSINESS_ID,
                PRODUCT_ID
        )).thenReturn(Optional.of(recipe));

        when(ingredients.findAllByBusinessIdAndRecipeIdOrderByIdAsc(
                BUSINESS_ID,
                RECIPE_ID
        )).thenReturn(List.of(ingredient));

        // Act

        RecipeResponse response = cache.getRecipeById(
                BUSINESS_ID,
                PRODUCT_ID,
                RECIPE_ID,
                product
        );

        // Assert

        assertNotNull(response);

        assertEquals(RECIPE_ID, response.id());

        assertEquals(1, response.version());

        assertEquals(1, response.ingredients().size());

        verify(recipes)
                .findByIdAndBusinessIdAndProductId(
                        RECIPE_ID,
                        BUSINESS_ID,
                        PRODUCT_ID
                );

        verify(ingredients)
                .findAllByBusinessIdAndRecipeIdOrderByIdAsc(
                        BUSINESS_ID,
                        RECIPE_ID
                );
    }


    // -------------------------------------------------
    // Test 4: Missing recipe detail
    // Existing test preserved and strengthened
    // -------------------------------------------------

    @Test
    void missingDetailIsAnExceptionAndDoesNotLoadIngredients() {

        when(recipes.findByIdAndBusinessIdAndProductId(
                999L,
                BUSINESS_ID,
                PRODUCT_ID
        )).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> cache.getRecipeById(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        999L,
                        createProduct()
                )
        );

        assertEquals(
                "Recipe not found",
                exception.getMessage()
        );

        verifyNoInteractions(ingredients);
    }


    // -------------------------------------------------
    // Test 5: Recipe history and bulk snapshot retrieval
    // Existing test preserved and strengthened
    // -------------------------------------------------

    @Test
    void historyLoadsSnapshotsInOneQueryAndKeepsVersionOrder() {

        Product product = createProduct();

        ProductRecipe first = ProductRecipe.builder()
                .id(5L)
                .businessId(BUSINESS_ID)
                .productId(PRODUCT_ID)
                .version(1)
                .servingsPerBatch(61)
                .build();

        ProductRecipe second = ProductRecipe.builder()
                .id(6L)
                .businessId(BUSINESS_ID)
                .productId(PRODUCT_ID)
                .version(2)
                .servingsPerBatch(61)
                .build();

        RecipeIngredient original = RecipeIngredient.builder()
                .recipeId(5L)
                .normalizedQuantity(new BigDecimal("150.000"))
                .build();

        RecipeIngredient replacement = RecipeIngredient.builder()
                .recipeId(6L)
                .normalizedQuantity(new BigDecimal("180.000"))
                .build();

        when(recipes.findAllByBusinessIdAndProductIdOrderByVersionDesc(
                BUSINESS_ID,
                PRODUCT_ID
        )).thenReturn(List.of(second, first));

        when(ingredients.findAllByBusinessIdAndRecipeIdInOrderByRecipeIdAscIdAsc(
                BUSINESS_ID,
                List.of(6L, 5L)
        )).thenReturn(List.of(original, replacement));

        // Act

        List<RecipeResponse> history = cache.getRecipeHistory(
                BUSINESS_ID,
                PRODUCT_ID,
                product
        );

        // Assert

        assertEquals(2, history.size());

        assertEquals(
                List.of(2, 1),
                history.stream()
                        .map(RecipeResponse::version)
                        .toList()
        );

        assertEquals(
                new BigDecimal("150.000"),
                history.get(1)
                        .ingredients()
                        .getFirst()
                        .normalizedQuantity()
        );

        assertEquals(
                new BigDecimal("180.000"),
                history.getFirst()
                        .ingredients()
                        .getFirst()
                        .normalizedQuantity()
        );

        assertEquals(
                new BigDecimal("732.00"),
                history.getFirst()
                        .estimatedRevenuePerBatch()
        );

        verify(ingredients)
                .findAllByBusinessIdAndRecipeIdInOrderByRecipeIdAscIdAsc(
                        BUSINESS_ID,
                        List.of(6L, 5L)
                );

        verifyNoMoreInteractions(ingredients);
    }


    // -------------------------------------------------
    // Test 6: Empty recipe history
    // -------------------------------------------------

    @Test
    void shouldReturnEmptyHistoryWhenNoRecipesExist() {

        // Arrange

        when(recipes.findAllByBusinessIdAndProductIdOrderByVersionDesc(
                BUSINESS_ID,
                PRODUCT_ID
        )).thenReturn(List.of());

        // Act

        List<RecipeResponse> history = cache.getRecipeHistory(
                BUSINESS_ID,
                PRODUCT_ID,
                createProduct()
        );

        // Assert

        assertNotNull(history);

        assertTrue(history.isEmpty());

        verifyNoInteractions(ingredients);
    }


    // -------------------------------------------------
    // Test 7: History without ingredient snapshots
    // -------------------------------------------------

    @Test
    void shouldHandleHistoryWithoutIngredientSnapshots() {

        // Arrange

        ProductRecipe recipe = createRecipe();

        when(recipes.findAllByBusinessIdAndProductIdOrderByVersionDesc(
                BUSINESS_ID,
                PRODUCT_ID
        )).thenReturn(List.of(recipe));

        when(ingredients.findAllByBusinessIdAndRecipeIdInOrderByRecipeIdAscIdAsc(
                BUSINESS_ID,
                List.of(RECIPE_ID)
        )).thenReturn(List.of());

        // Act

        List<RecipeResponse> history = cache.getRecipeHistory(
                BUSINESS_ID,
                PRODUCT_ID,
                createProduct()
        );

        // Assert

        assertEquals(1, history.size());

        assertEquals(RECIPE_ID, history.getFirst().id());

        assertTrue(
                history.getFirst().ingredients().isEmpty()
        );

        assertEquals(
                new BigDecimal("732.00"),
                history.getFirst().estimatedRevenuePerBatch()
        );
    }


    // -------------------------------------------------
    // Test 8: Volume-based recipe calculation
    // -------------------------------------------------

    @Test
    void shouldCalculateVolumeBasedRecipeResponse() {

        // Arrange

        Product product = createProduct();

        ProductRecipe recipe = ProductRecipe.builder()
                .id(RECIPE_ID)
                .businessId(BUSINESS_ID)
                .productId(PRODUCT_ID)
                .version(1)
                .outputMode(RecipeOutputMode.VOLUME_BASED)
                .usableOutputVolumeMl(new BigDecimal("4000.000"))
                .servingSizeMl(new BigDecimal("65.000"))
                .servingsPerBatch(61)
                .build();

        when(ingredients.findAllByBusinessIdAndRecipeIdOrderByIdAsc(
                BUSINESS_ID,
                RECIPE_ID
        )).thenReturn(List.of(createIngredient()));

        // Act

        RecipeResponse response = cache.buildRecipeResponse(
                product,
                recipe
        );

        // Assert

        assertNotNull(response);

        assertEquals(
                RECIPE_ID,
                response.id()
        );

        assertEquals(
                RecipeOutputMode.VOLUME_BASED,
                response.outputMode()
        );

        assertEquals(
                new BigDecimal("4000.000"),
                response.usableOutputVolumeMl()
        );

        assertEquals(
                new BigDecimal("65.000"),
                response.servingSizeMl()
        );

        assertEquals(
                61,
                response.servingsPerBatch()
        );

        assertEquals(
                new BigDecimal("35.000"),
                response.remainingVolumeMl()
        );

        assertEquals(
                new BigDecimal("732.00"),
                response.estimatedRevenuePerBatch()
        );

        assertEquals(
                1,
                response.ingredients().size()
        );

        verify(ingredients)
                .findAllByBusinessIdAndRecipeIdOrderByIdAsc(
                        BUSINESS_ID,
                        RECIPE_ID
                );

        verifyNoMoreInteractions(ingredients);
    }

    // -------------------------------------------------
    // Test 9: Single recipe JSON serialization
    // -------------------------------------------------

    @Test
    void shouldRoundTripSingleRecipeJson() {

        // Arrange

        var mapper = JsonMapper.builder().build();

        var serializer =
                new JacksonJsonRedisSerializer<>(
                        mapper,
                        RecipeResponse.class
                );

        RecipeIngredientResponse ingredient =
                RecipeIngredientResponse.builder()
                        .ingredientName("Tea powder")
                        .normalizedQuantity(
                                new BigDecimal("150.125")
                        )
                        .build();

        RecipeResponse recipe = RecipeResponse.builder()
                .id(RECIPE_ID)
                .createdAt(
                        Instant.parse("2026-01-01T00:00:00Z")
                )
                .ingredients(List.of(ingredient))
                .build();

        // Act

        byte[] encoded = serializer.serialize(recipe);

        RecipeResponse decoded = serializer.deserialize(encoded);

        // Assert

        assertNotNull(encoded);

        assertNotNull(decoded);

        assertTrue(
                new String(
                        encoded,
                        StandardCharsets.UTF_8
                ).startsWith("{")
        );

        assertEquals(recipe, decoded);

        assertInstanceOf(
                RecipeIngredientResponse.class,
                decoded.ingredients().getFirst()
        );
    }


    // -------------------------------------------------
    // Test 10: Recipe history JSON serialization
    // Existing test preserved
    // -------------------------------------------------

    @Test
    void typedHistoryJsonRoundTripsNestedSnapshotsAndTime() {

        var mapper = JsonMapper.builder().build();

        var listType = mapper.getTypeFactory()
                .constructCollectionType(
                        List.class,
                        RecipeResponse.class
                );

        var serializer =
                new JacksonJsonRedisSerializer<List<RecipeResponse>>(
                        mapper,
                        listType
                );

        var ingredient = RecipeIngredientResponse.builder()
                .ingredientName("Tea powder")
                .normalizedQuantity(new BigDecimal("150.125"))
                .build();

        var recipe = RecipeResponse.builder()
                .id(RECIPE_ID)
                .createdAt(
                        Instant.parse("2026-01-01T00:00:00Z")
                )
                .ingredients(List.of(ingredient))
                .build();

        byte[] encoded = serializer.serialize(List.of(recipe));

        assertTrue(
                new String(
                        encoded,
                        StandardCharsets.UTF_8
                ).startsWith("[{")
        );

        var history = serializer.deserialize(encoded);

        assertEquals(List.of(recipe), history);

        assertInstanceOf(
                RecipeIngredientResponse.class,
                history.getFirst().ingredients().getFirst()
        );
    }
}
