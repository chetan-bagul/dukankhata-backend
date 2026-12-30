package com.dukanKhataBackend.demo.modules.recipe.service.impl;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.common.exception.RecipeConflictException;

import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;
import com.dukanKhataBackend.demo.modules.product.repository.ProductRepository;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;

import com.dukanKhataBackend.demo.modules.recipe.dto.request.CreateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.UpdateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipePreviewRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipeIngredientRequest;

import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipePreviewResponse;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;

import com.dukanKhataBackend.demo.modules.recipe.cache.RecipeCacheService;
import com.dukanKhataBackend.demo.modules.recipe.entity.ProductRecipe;
import com.dukanKhataBackend.demo.modules.recipe.entity.RecipeIngredient;

import com.dukanKhataBackend.demo.modules.recipe.enums.RecipeOutputMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.ProductionLossMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.BatchCalculationMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.MeasurementUnit;

import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeMapper;
import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeIngredientMapper;

import com.dukanKhataBackend.demo.modules.recipe.repository.ProductRecipeRepository;
import com.dukanKhataBackend.demo.modules.recipe.repository.RecipeIngredientRepository;

import com.dukanKhataBackend.demo.modules.recipe.security.RecipeBusinessAccess;

import com.dukanKhataBackend.demo.modules.recipe.calculation.RecipeCalculationService;
import com.dukanKhataBackend.demo.modules.recipe.calculation.model.RecipeCalculationResult;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecipeServiceImplTest {

    private static final Long BUSINESS_ID = 1L;

    private static final Long PRODUCT_ID = 10L;

    private static final Long RECIPE_ID = 100L;

    private static final Long INGREDIENT_ID = 20L;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private IngredientRepository ingredientRepository;

    @Mock
    private IngredientPackageRepository packageRepository;

    @Mock
    private ProductRecipeRepository recipeRepository;

    @Mock
    private RecipeIngredientRepository recipeIngredientRepository;

    @Mock
    private RecipeMapper recipeMapper;

    @Mock
    private RecipeIngredientMapper recipeIngredientMapper;

    @Mock
    private RecipeCalculationService calculationService;

    @Mock
    private RecipeBusinessAccess businessAccess;

    @Mock
    private RecipeCacheService recipeCache;

    @InjectMocks
    private RecipeServiceImpl recipeService;

    @Test
    void deniesUnownedReadsBeforeAccessingTheCache() {
        when(businessAccess.requireOwnedBusiness(BUSINESS_ID))
                .thenThrow(new ResourceNotFoundException("Business not found"));

        assertThrows(ResourceNotFoundException.class, () -> recipeService.getActiveRecipe(BUSINESS_ID, PRODUCT_ID));
        assertThrows(ResourceNotFoundException.class, () -> recipeService.getRecipeHistory(BUSINESS_ID, PRODUCT_ID));
        assertThrows(ResourceNotFoundException.class, () -> recipeService.getRecipeById(BUSINESS_ID, PRODUCT_ID, RECIPE_ID));
        verifyNoInteractions(productRepository, recipeCache);
    }

    private Product product;

    private ProductRecipe currentRecipe;

    private Ingredient ingredient;

    private CreateRecipeRequest request;

    @BeforeEach
    void setUp() {

        product = Product.builder()
                .id(PRODUCT_ID)
                .businessId(BUSINESS_ID)
                .name("Regular Tea")
                .trackingType(ProductTrackingType.BATCH_BASED)
                .sellingUnit("Glass")
                .sellingPrice(new BigDecimal("12.00"))
                .active(true)
                .build();

        currentRecipe = ProductRecipe.builder()
                .id(RECIPE_ID)
                .businessId(BUSINESS_ID)
                .productId(PRODUCT_ID)
                .version(1)
                .batchUnit("Jar")
                .outputMode(RecipeOutputMode.VOLUME_BASED)
                .lossMode(ProductionLossMode.NONE)
                .estimatedInputVolumeMl(
                        new BigDecimal("3000.000")
                )
                .usableOutputVolumeMl(
                        new BigDecimal("3000.000")
                )
                .servingSizeMl(
                        new BigDecimal("65.000")
                )
                .servingsPerBatch(46)
                .batchCalculationMode(
                        BatchCalculationMode.COMBINED_VOLUME
                )
                .active(true)
                .build();

        ingredient = Ingredient.builder()
                .id(INGREDIENT_ID)
                .businessId(BUSINESS_ID)
                .name("Milk")
                .baseUnit(BaseUnit.ML)
                .active(true)
                .build();

        request = createRequest(
                List.of(
                        new RecipeIngredientRequest(
                                INGREDIENT_ID,
                                null,
                                new BigDecimal("3"),
                                MeasurementUnit.LITRE
                        )
                )
        );
    }

    // TEST 1: Reject duplicate active recipe

    @Test
    void shouldRejectDuplicateActiveRecipe() {

        mockLockedProduct();

        when(recipeRepository
                .existsByBusinessIdAndProductIdAndActiveTrue(
                        BUSINESS_ID,
                        PRODUCT_ID
                ))
                .thenReturn(true);

        assertThrows(
                DuplicateResourceException.class,
                () -> recipeService.createRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        request
                )
        );

        verify(recipeRepository, never())
                .saveAndFlush(any(ProductRecipe.class));
    }

    // TEST 2: Reject quantity-based product

    @Test
    void shouldRejectQuantityBasedProduct() {

        product = Product.builder()
                .id(PRODUCT_ID)
                .businessId(BUSINESS_ID)
                .name("Water Bottle")
                .trackingType(ProductTrackingType.QUANTITY_BASED)
                .sellingUnit("Bottle")
                .sellingPrice(new BigDecimal("10.00"))
                .active(true)
                .build();

        mockLockedProduct();

        assertThrows(
                BusinessException.class,
                () -> recipeService.createRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        request
                )
        );

        verifyNoInteractions(recipeRepository);
    }

    // TEST 3: Reject archived product

    @Test
    void shouldRejectArchivedProduct() {

        product.setActive(false);

        mockLockedProduct();

        assertThrows(
                BusinessException.class,
                () -> recipeService.createRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        request
                )
        );

        verifyNoInteractions(recipeRepository);
    }

    // TEST 4: Reject unauthorized business

    @Test
    void shouldRejectUnauthorizedBusiness() {

        doThrow(new ResourceNotFoundException(
                "Business not found"
        )).when(businessAccess)
                .lockActiveBusiness(BUSINESS_ID);

        assertThrows(
                ResourceNotFoundException.class,
                () -> recipeService.createRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        request
                )
        );

        verifyNoInteractions(
                productRepository,
                recipeRepository
        );
    }

    // TEST 5: Reject outdated recipe update

    @Test
    void shouldRejectOutdatedRecipeUpdate() {

        mockLockedProduct();

        mockActiveRecipe();

        UpdateRecipeRequest updateRequest =
                new UpdateRecipeRequest(
                        2,
                        request
                );

        assertThrows(
                RecipeConflictException.class,
                () -> recipeService.updateRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        updateRequest
                )
        );

        assertTrue(currentRecipe.isActive());

        verify(recipeRepository, never())
                .saveAndFlush(any(ProductRecipe.class));
    }

    // TEST 6: Reject outdated archive request

    @Test
    void shouldRejectOutdatedArchiveRequest() {

        mockLockedProduct();

        mockActiveRecipe();

        assertThrows(
                RecipeConflictException.class,
                () -> recipeService.archiveRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        2
                )
        );

        assertTrue(currentRecipe.isActive());

        verify(recipeRepository, never())
                .saveAndFlush(any(ProductRecipe.class));
    }

    // TEST 7: Archive active recipe
    @Test
    void shouldArchiveActiveRecipeSuccessfully() {

        // Arrange

        mockLockedProduct();

        mockActiveRecipe();

        when(recipeRepository.saveAndFlush(currentRecipe))
                .thenReturn(currentRecipe);

        // Act

        recipeService.archiveRecipe(
                BUSINESS_ID,
                PRODUCT_ID,
                1
        );

        // Assert

        assertFalse(currentRecipe.isActive());

        InOrder order = inOrder(
                recipeRepository,
                recipeCache
        );

        order.verify(recipeRepository)
                .saveAndFlush(currentRecipe);

        order.verify(recipeCache)
                .evictRecipeVersion(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        RECIPE_ID
                );

        verify(recipeIngredientRepository, never())
                .deleteAll();
    }

    // TEST 8: Reject missing active recipe

    @Test
    void shouldRejectMissingActiveRecipe() {

        when(productRepository.findByIdAndBusinessId(
                PRODUCT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.of(product));

        when(recipeCache.getActiveRecipe(BUSINESS_ID, PRODUCT_ID, product))
                .thenThrow(new ResourceNotFoundException("Active recipe not found"));

        assertThrows(
                ResourceNotFoundException.class,
                () -> recipeService.getActiveRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID
                )
        );
    }

    // TEST 9: Reject duplicate ingredient IDs

    @Test
    void shouldRejectDuplicateIngredients() {

        mockLockedProduct();

        RecipeIngredientRequest duplicate =
                new RecipeIngredientRequest(
                        INGREDIENT_ID,
                        null,
                        new BigDecimal("1"),
                        MeasurementUnit.LITRE
                );

        CreateRecipeRequest invalidRequest =
                createRequest(
                        List.of(
                                duplicate,
                                duplicate
                        )
                );

        assertThrows(
                BusinessException.class,
                () -> recipeService.createRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        invalidRequest
                )
        );

        verifyNoInteractions(ingredientRepository);

        verifyNoInteractions(calculationService);
    }

    // TEST 10: Reject archived ingredient

    @Test
    void shouldRejectArchivedIngredient() {

        mockLockedProduct();

        ingredient.setActive(false);

        when(ingredientRepository.findAllByBusinessIdAndIdIn(
                eq(BUSINESS_ID),
                anyCollection()
        )).thenReturn(List.of(ingredient));

        assertThrows(
                BusinessException.class,
                () -> recipeService.createRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        request
                )
        );

        verifyNoInteractions(calculationService);
    }

    // TEST 11: Preview must not save records

    @Test
    void shouldPreviewWithoutSavingRecords() {

        when(productRepository.findByIdAndBusinessId(
                PRODUCT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.of(product));

        mockIngredientLookup();

        RecipePreviewResponse expected =
                createPreview();

        RecipeCalculationResult calculation =
                mock(RecipeCalculationResult.class);

        when(calculation.preview())
                .thenReturn(expected);

        when(calculationService.calculate(
                eq(product),
                eq(request),
                eq(3),
                anyMap(),
                anyMap()
        )).thenReturn(calculation);

        RecipePreviewResponse result =
                recipeService.previewRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        new RecipePreviewRequest(
                                request,
                                3
                        )
                );

        assertEquals(expected, result);

        verifyNoInteractions(recipeRepository);

        verifyNoInteractions(recipeIngredientRepository);
    }

    // TEST 12: Reject invalid batch count

    @Test
    void shouldRejectInvalidBatchCount() {

        when(productRepository.findByIdAndBusinessId(
                PRODUCT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.of(product));

        assertThrows(
                BusinessException.class,
                () -> recipeService.previewRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        new RecipePreviewRequest(
                                request,
                                0
                        )
                )
        );

        verifyNoInteractions(calculationService);
    }

    // TEST 13: Create next recipe version

    @Test
    void shouldCreateNextRecipeVersion() {

        mockLockedProduct();

        mockIngredientLookup();

        when(recipeRepository.findLatestVersion(
                BUSINESS_ID,
                PRODUCT_ID
        )).thenReturn(2);

        RecipeCalculationResult calculation =
                mockCalculation();

        ProductRecipe newRecipe =
                ProductRecipe.builder()
                        .id(101L)
                        .businessId(BUSINESS_ID)
                        .productId(PRODUCT_ID)
                        .version(3)
                        .active(true)
                        .build();

        mockRecipePersistence(
                newRecipe,
                3
        );

        recipeService.createRecipe(
                BUSINESS_ID,
                PRODUCT_ID,
                request
        );

        verify(recipeMapper).toEntity(
                eq(product),
                eq(request),
                eq(3),
                any(BigDecimal.class),
                any(BigDecimal.class),
                eq(46)
        );

        verify(recipeRepository)
                .saveAndFlush(newRecipe);

        verify(recipeIngredientRepository)
                .saveAllAndFlush(anyList());
    }

    // TEST 14: Archive old version before saving new version

    @Test
    void shouldArchiveOldVersionBeforeSavingNewVersion() {

        mockLockedProduct();

        mockActiveRecipe();

        mockIngredientLookup();

        when(recipeRepository.findLatestVersion(
                BUSINESS_ID,
                PRODUCT_ID
        )).thenReturn(1);

        mockCalculation();

        ProductRecipe newRecipe =
                ProductRecipe.builder()
                        .id(102L)
                        .businessId(BUSINESS_ID)
                        .productId(PRODUCT_ID)
                        .version(2)
                        .active(true)
                        .build();

        when(recipeRepository.saveAndFlush(currentRecipe))
                .thenReturn(currentRecipe);

        mockRecipePersistence(
                newRecipe,
                2
        );

        recipeService.updateRecipe(
                BUSINESS_ID,
                PRODUCT_ID,
                new UpdateRecipeRequest(
                        1,
                        request
                )
        );

        assertFalse(currentRecipe.isActive());

        assertTrue(newRecipe.isActive());

        InOrder order = inOrder(
                businessAccess,
                productRepository,
                recipeRepository,
                recipeIngredientRepository
        );

        order.verify(businessAccess)
                .lockActiveBusiness(BUSINESS_ID);

        order.verify(productRepository)
                .findByIdAndBusinessIdForUpdate(
                        PRODUCT_ID,
                        BUSINESS_ID
                );

        order.verify(recipeRepository)
                .saveAndFlush(currentRecipe);

        order.verify(recipeRepository)
                .saveAndFlush(newRecipe);

        order.verify(recipeIngredientRepository)
                .saveAllAndFlush(anyList());
    }

    // Reusable test methods

    private void mockLockedProduct() {

        when(productRepository.findByIdAndBusinessIdForUpdate(
                PRODUCT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.of(product));
    }

    private void mockActiveRecipe() {

        when(recipeRepository
                .findByBusinessIdAndProductIdAndActiveTrue(
                        BUSINESS_ID,
                        PRODUCT_ID
                ))
                .thenReturn(Optional.of(currentRecipe));
    }

    private void mockIngredientLookup() {

        when(ingredientRepository.findAllByBusinessIdAndIdIn(
                eq(BUSINESS_ID),
                anyCollection()
        )).thenReturn(List.of(ingredient));
    }

    private CreateRecipeRequest createRequest(
            List<RecipeIngredientRequest> ingredients
    ) {

        return new CreateRecipeRequest(
                "Jar",
                RecipeOutputMode.VOLUME_BASED,
                ProductionLossMode.NONE,
                new BigDecimal("3000"),
                null,
                null,
                null,
                new BigDecimal("65"),
                null,
                BatchCalculationMode.COMBINED_VOLUME,
                ingredients
        );
    }

    private RecipePreviewResponse createPreview() {

        return RecipePreviewResponse.builder()
                .productId(PRODUCT_ID)
                .productName("Regular Tea")
                .estimatedInputVolumePerBatchMl(
                        new BigDecimal("3000.000")
                )
                .usableOutputPerBatchMl(
                        new BigDecimal("3000.000")
                )
                .servingsPerBatch(46)
                .remainingVolumePerBatchMl(
                        new BigDecimal("10.000")
                )
                .estimatedRevenuePerBatch(
                        new BigDecimal("552.00")
                )
                .build();
    }

    private RecipeCalculationResult mockCalculation() {

        RecipeCalculationResult calculation =
                mock(RecipeCalculationResult.class);

        when(calculation.preview())
                .thenReturn(createPreview());

        when(calculation.calculatedIngredients())
                .thenReturn(List.of());

        when(calculationService.calculate(
                eq(product),
                eq(request),
                eq(1),
                anyMap(),
                anyMap()
        )).thenReturn(calculation);

        return calculation;
    }

    private void mockRecipePersistence(
            ProductRecipe newRecipe,
            Integer version
    ) {

        when(recipeMapper.toEntity(
                eq(product),
                eq(request),
                eq(version),
                any(BigDecimal.class),
                any(BigDecimal.class),
                eq(46)
        )).thenReturn(newRecipe);

        when(recipeRepository.saveAndFlush(newRecipe))
                .thenReturn(newRecipe);

        when(recipeIngredientRepository.saveAllAndFlush(
                anyList()
        )).thenReturn(List.of());
    }

    @Test
    void shouldDelegateActiveRecipeReadToCache() {

        // Arrange

        when(productRepository.findByIdAndBusinessId(
                PRODUCT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.of(product));

        RecipeResponse expected = RecipeResponse.builder()
                .id(RECIPE_ID)
                .businessId(BUSINESS_ID)
                .productId(PRODUCT_ID)
                .productName("Regular Tea")
                .version(1)
                .active(true)
                .build();

        when(recipeCache.getActiveRecipe(
                BUSINESS_ID,
                PRODUCT_ID,
                product
        )).thenReturn(expected);

        // Act

        RecipeResponse result = recipeService.getActiveRecipe(
                BUSINESS_ID,
                PRODUCT_ID
        );

        // Assert

        assertSame(expected, result);

        InOrder order = inOrder(
                businessAccess,
                productRepository,
                recipeCache
        );

        order.verify(businessAccess)
                .requireOwnedBusiness(BUSINESS_ID);

        order.verify(productRepository)
                .findByIdAndBusinessId(
                        PRODUCT_ID,
                        BUSINESS_ID
                );

        order.verify(recipeCache)
                .getActiveRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        product
                );

        verifyNoInteractions(
                recipeRepository,
                recipeIngredientRepository
        );
    }
    @Test
    void shouldDelegateRecipeDetailReadToCache() {

        // Arrange

        when(productRepository.findByIdAndBusinessId(
                PRODUCT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.of(product));

        RecipeResponse expected = RecipeResponse.builder()
                .id(RECIPE_ID)
                .businessId(BUSINESS_ID)
                .productId(PRODUCT_ID)
                .version(1)
                .active(true)
                .build();

        when(recipeCache.getRecipeById(
                BUSINESS_ID,
                PRODUCT_ID,
                RECIPE_ID,
                product
        )).thenReturn(expected);

        // Act

        RecipeResponse result = recipeService.getRecipeById(
                BUSINESS_ID,
                PRODUCT_ID,
                RECIPE_ID
        );

        // Assert

        assertSame(expected, result);

        InOrder order = inOrder(
                businessAccess,
                productRepository,
                recipeCache
        );

        order.verify(businessAccess)
                .requireOwnedBusiness(BUSINESS_ID);

        order.verify(productRepository)
                .findByIdAndBusinessId(
                        PRODUCT_ID,
                        BUSINESS_ID
                );

        order.verify(recipeCache)
                .getRecipeById(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        RECIPE_ID,
                        product
                );

        verifyNoInteractions(
                recipeRepository,
                recipeIngredientRepository
        );
    }
    @Test
    void shouldDelegateRecipeHistoryReadToCache() {

        // Arrange

        when(productRepository.findByIdAndBusinessId(
                PRODUCT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.of(product));

        RecipeResponse latest = RecipeResponse.builder()
                .id(101L)
                .version(2)
                .active(true)
                .build();

        RecipeResponse previous = RecipeResponse.builder()
                .id(RECIPE_ID)
                .version(1)
                .active(false)
                .build();

        List<RecipeResponse> expected = List.of(
                latest,
                previous
        );

        when(recipeCache.getRecipeHistory(
                BUSINESS_ID,
                PRODUCT_ID,
                product
        )).thenReturn(expected);

        // Act

        List<RecipeResponse> result =
                recipeService.getRecipeHistory(
                        BUSINESS_ID,
                        PRODUCT_ID
                );

        // Assert

        assertSame(expected, result);

        assertEquals(2, result.size());

        assertEquals(2, result.getFirst().version());

        assertEquals(1, result.getLast().version());

        InOrder order = inOrder(
                businessAccess,
                productRepository,
                recipeCache
        );

        order.verify(businessAccess)
                .requireOwnedBusiness(BUSINESS_ID);

        order.verify(productRepository)
                .findByIdAndBusinessId(
                        PRODUCT_ID,
                        BUSINESS_ID
                );

        order.verify(recipeCache)
                .getRecipeHistory(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        product
                );

        verifyNoInteractions(
                recipeRepository,
                recipeIngredientRepository
        );
    }
    @Test
    void shouldRejectMissingProductBeforeCacheAccess() {

        // Arrange

        when(productRepository.findByIdAndBusinessId(
                PRODUCT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.empty());

        // Act and Assert

        assertThrows(
                ResourceNotFoundException.class,
                () -> recipeService.getActiveRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID
                )
        );

        assertThrows(
                ResourceNotFoundException.class,
                () -> recipeService.getRecipeHistory(
                        BUSINESS_ID,
                        PRODUCT_ID
                )
        );

        assertThrows(
                ResourceNotFoundException.class,
                () -> recipeService.getRecipeById(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        RECIPE_ID
                )
        );

        verifyNoInteractions(
                recipeCache,
                recipeRepository,
                recipeIngredientRepository
        );
    }

    @Test
    void shouldRejectInvalidRecipeIdBeforeCacheAccess() {

        // Arrange
        // Provide an existing product so that product
        // validation succeeds before recipe ID validation.

        when(productRepository.findByIdAndBusinessId(
                PRODUCT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.of(product));

        // Act and Assert
        // Reject zero recipe ID.

        assertThrows(
                BusinessException.class,
                () -> recipeService.getRecipeById(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        0L
                )
        );

        // Reject negative recipe ID.

        assertThrows(
                BusinessException.class,
                () -> recipeService.getRecipeById(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        -1L
                )
        );

        // Verify that product validation occurred twice.

        verify(productRepository, times(2))
                .findByIdAndBusinessId(
                        PRODUCT_ID,
                        BUSINESS_ID
                );

        // Verify that invalid requests never reach
        // the cache or recipe repositories.

        verifyNoInteractions(
                recipeCache,
                recipeRepository,
                recipeIngredientRepository
        );
    }

    @Test
    void shouldNotEvictCacheWhenRecipePersistenceFails() {

        // Arrange

        mockLockedProduct();

        mockIngredientLookup();

        when(recipeRepository.findLatestVersion(
                BUSINESS_ID,
                PRODUCT_ID
        )).thenReturn(0);

        RecipeCalculationResult calculation =
                mock(RecipeCalculationResult.class);

        when(calculation.preview())
                .thenReturn(createPreview());

        when(calculationService.calculate(
                eq(product),
                eq(request),
                eq(1),
                anyMap(),
                anyMap()
        )).thenReturn(calculation);

        ProductRecipe newRecipe = ProductRecipe.builder()
                .businessId(BUSINESS_ID)
                .productId(PRODUCT_ID)
                .version(1)
                .active(true)
                .build();

        when(recipeMapper.toEntity(
                eq(product),
                eq(request),
                eq(1),
                any(BigDecimal.class),
                any(BigDecimal.class),
                eq(46)
        )).thenReturn(newRecipe);

        when(recipeRepository.saveAndFlush(newRecipe))
                .thenThrow(
                        new IllegalStateException(
                                "Simulated database failure"
                        )
                );

        // Act

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> recipeService.createRecipe(
                        BUSINESS_ID,
                        PRODUCT_ID,
                        request
                )
        );

        // Assert

        assertEquals(
                "Simulated database failure",
                exception.getMessage()
        );

        verify(recipeRepository)
                .saveAndFlush(newRecipe);

        verifyNoInteractions(recipeCache);

        verifyNoInteractions(recipeIngredientRepository);
    }

}
