package com.dukanKhataBackend.demo.modules.inventory.service.impl;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.modules.ingredient.cache.IngredientCacheService;
import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;
import com.dukanKhataBackend.demo.modules.inventory.cache.InventoryCacheService;
import com.dukanKhataBackend.demo.modules.inventory.calculation.*;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventorySummaryResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.*;
import com.dukanKhataBackend.demo.modules.inventory.entity.InventoryItem;
import com.dukanKhataBackend.demo.modules.inventory.entity.StockMovement;
import com.dukanKhataBackend.demo.modules.inventory.enums.*;
import com.dukanKhataBackend.demo.modules.inventory.mapper.InventoryItemMapper;
import com.dukanKhataBackend.demo.modules.inventory.mapper.StockMovementMapper;
import com.dukanKhataBackend.demo.modules.inventory.repository.*;
import com.dukanKhataBackend.demo.modules.inventory.service.InventoryItemDetailsResolver;
import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;
import com.dukanKhataBackend.demo.modules.product.repository.ProductRepository;
import com.dukanKhataBackend.demo.modules.recipe.security.RecipeBusinessAccess;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class InventoryServiceImplTest {

    private static final Long BUSINESS = 1L;
    private static final Long MILK = 10L;
    private static final Long ITEM = 20L;
    private static final Long PACKAGE = 30L;
    private static final ValidatorFactory VALIDATION = Validation.buildDefaultValidatorFactory();

    private RecipeBusinessAccess access;
    private InventoryItemRepository inventory;
    private StockMovementRepository movements;
    private StockMovementHistoryQuery history;
    private IngredientRepository ingredients;
    private IngredientPackageRepository packages;
    private ProductRepository products;
    private IngredientCacheService cache;
    private InventoryServiceImpl service;
    private InventoryCacheService inventoryCache;
    private Ingredient milk;

    @BeforeEach
    void setUp() {
        access = mock(RecipeBusinessAccess.class);
        inventory = mock(InventoryItemRepository.class);
        movements = mock(StockMovementRepository.class);
        history = mock(StockMovementHistoryQuery.class);
        ingredients = mock(IngredientRepository.class);
        packages = mock(IngredientPackageRepository.class);
        products = mock(ProductRepository.class);
        cache = mock(IngredientCacheService.class);
        inventoryCache = mock(InventoryCacheService.class);

        InventoryQuantityCalculator quantity = new InventoryQuantityCalculator();
        InventoryCostCalculator cost = new InventoryCostCalculator();
        service = new InventoryServiceImpl(access, inventory, movements, history,
                ingredients, packages, products, cache,
                new InventoryItemDetailsResolver(ingredients, mock(EntityManager.class)),
                new InventoryItemMapper(), new StockMovementMapper(), quantity, cost,
                new StockCalculationEngine(quantity, cost), VALIDATION.getValidator(), inventoryCache);

        milk = Ingredient.builder().id(MILK).businessId(BUSINESS)
                .name("Milk").baseUnit(BaseUnit.ML).build();
        when(ingredients.findByIdAndBusinessId(MILK, BUSINESS)).thenReturn(Optional.of(milk));
        when(inventory.saveAndFlush(any(InventoryItem.class))).thenAnswer(invocation -> {
            InventoryItem item = invocation.getArgument(0);
            if (item.getId() == null) {
                ReflectionTestUtils.setField(item, "id", ITEM);
            }
            ReflectionTestUtils.setField(item, "version", 0L);
            return item;
        });
    }

    @AfterAll
    static void closeValidator() {
        VALIDATION.close();
    }

    @Test
    void openingUsingPackagesCreatesOneMovementAndEnablesTracking() {
        when(packages.findByIdAndBusinessIdAndIngredientIdAndActiveTrue(PACKAGE, BUSINESS, MILK))
                .thenReturn(Optional.of(IngredientPackage.builder().id(PACKAGE)
                        .businessId(BUSINESS).ingredientId(MILK).baseUnit(BaseUnit.ML)
                        .quantityPerPackage(decimal("1000")).build()));

        var result = service.initializeInventory(BUSINESS, new InitializeInventoryRequest(
                InventoryItemType.INGREDIENT, MILK, null,
                new OpeningStockRequest(decimal("5"), decimal("300"), PACKAGE), decimal("1000")));

        assertAmount("5000", result.currentQuantity());
        assertAmount("0.06", result.averageUnitCost());
        assertAmount("300", result.inventoryValue());
        assertTrue(result.inventoryTrackingEnabled());

        ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
        verify(movements).save(captor.capture());
        assertEquals(StockMovementType.OPENING_STOCK, captor.getValue().getMovementType());
        assertAmount("0", captor.getValue().getQuantityBefore());
        assertAmount("5000", captor.getValue().getQuantityAfter());
        verify(cache).evictIngredientCaches(BUSINESS, MILK);
        verify(inventoryCache).evictInventoryCaches(BUSINESS);
        InOrder order = inOrder(access, inventory, movements);
        order.verify(access).lockActiveBusiness(BUSINESS);
        order.verify(inventory).saveAndFlush(any(InventoryItem.class));
        order.verify(movements).save(any(StockMovement.class));
    }

    @Test
    void zeroOpeningCreatesItemButNoMovement() {
        var result = service.initializeInventory(BUSINESS, new InitializeInventoryRequest(
                InventoryItemType.INGREDIENT, MILK, null,
                new OpeningStockRequest(BigDecimal.ZERO, BigDecimal.ZERO, null), BigDecimal.ZERO));
        assertTrue(result.outOfStock());
        assertTrue(result.lowStock());
        verifyNoInteractions(movements);
    }

    @Test
    void duplicateInitializationIsRejected() {
        when(inventory.existsByBusinessIdAndIngredientId(BUSINESS, MILK)).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> service.initializeInventory(BUSINESS,
                new InitializeInventoryRequest(InventoryItemType.INGREDIENT, MILK, null,
                        new OpeningStockRequest(BigDecimal.ONE, BigDecimal.ZERO, null), BigDecimal.ZERO)));
        verify(inventory, never()).saveAndFlush(any());
        verifyNoInteractions(movements);
    }

    @Test
    void disablingUntrackedWaterDoesNotCreateInventory() {
        assertTrue(service.updateIngredientTracking(BUSINESS, MILK,
                new UpdateIngredientTrackingRequest(false, null, null, null)).isEmpty());
        verify(inventory, never()).saveAndFlush(any());
        verifyNoInteractions(movements);
    }

    @Test
    void disablingExistingTrackingPreservesBalanceAndSuppressesAlerts() {
        InventoryItem item = existingMilk("500");
        var result = service.updateIngredientTracking(BUSINESS, MILK,
                new UpdateIngredientTrackingRequest(false, null, null, null)).orElseThrow();
        assertFalse(result.inventoryTrackingEnabled());
        assertFalse(result.lowStock());
        assertAmount("500", item.getCurrentQuantity());
        verifyNoInteractions(movements);
    }

    @Test
    void resumesWithReconciliationInsteadOfSecondOpening() {
        InventoryItem item = existingMilk("5000");
        milk.setInventoryTrackingEnabled(false);
        var result = service.updateIngredientTracking(BUSINESS, MILK,
                new UpdateIngredientTrackingRequest(true,
                        new OpeningStockRequest(decimal("4000"), decimal("240"), null),
                        null, "Physical stock count")).orElseThrow();
        assertTrue(result.inventoryTrackingEnabled());
        assertAmount("4000", item.getCurrentQuantity());
        ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
        verify(movements).save(captor.capture());
        assertEquals(StockMovementType.ADJUSTMENT_OUT, captor.getValue().getMovementType());
        assertAmount("-1000", captor.getValue().getQuantity());
    }

    @Test
    void resumeCannotSilentlyRevalueExistingStock() {
        existingMilk("5000");
        milk.setInventoryTrackingEnabled(false);
        assertThrows(BusinessException.class, () -> service.updateIngredientTracking(BUSINESS, MILK,
                new UpdateIngredientTrackingRequest(true,
                        new OpeningStockRequest(decimal("4000"), decimal("500"), null),
                        null, "New count")));
        verifyNoInteractions(movements);
        assertFalse(milk.isInventoryTrackingEnabled());
    }

    @Test
    void stockAdjustmentAddsAtExistingAverage() {
        existingMilk("5000");
        var result = service.adjustStock(BUSINESS, ITEM,
                new StockAdjustmentRequest(StockMovementType.ADJUSTMENT_IN, decimal("500"), null, "Correction"));
        assertAmount("5500", result.currentQuantity());
        assertAmount("0.06", result.averageUnitCost());
    }

    @Test
    void wastageDeductsStockAndRecordsReason() {
        existingMilk("5000");
        var result = service.recordStockLoss(BUSINESS, ITEM,
                new StockLossRequest(StockMovementType.WASTAGE, decimal("500"), null, "Spillage"));
        assertAmount("4500", result.currentQuantity());
        verify(inventoryCache).evictInventoryCaches(BUSINESS);
        ArgumentCaptor<StockMovement> captor = ArgumentCaptor.forClass(StockMovement.class);
        verify(movements).save(captor.capture());
        assertEquals("Spillage", captor.getValue().getReason());
        assertAmount("-500", captor.getValue().getQuantity());
    }

    @Test
    void insufficientStockCannotSaveBalanceOrMovement() {
        InventoryItem item = existingMilk("100");
        assertThrows(BusinessException.class, () -> service.recordStockLoss(BUSINESS, ITEM,
                new StockLossRequest(StockMovementType.DAMAGE, decimal("101"), null, "Bottle damaged")));
        assertAmount("100", item.getCurrentQuantity());
        verifyNoInteractions(inventoryCache);
        verify(inventory, never()).saveAndFlush(any());
        verifyNoInteractions(movements);
    }

    @Test
    void disabledIngredientCannotBeAdjusted() {
        existingMilk("100");
        milk.setInventoryTrackingEnabled(false);
        assertThrows(BusinessException.class, () -> service.adjustStock(BUSINESS, ITEM,
                new StockAdjustmentRequest(StockMovementType.ADJUSTMENT_IN, decimal("10"), null, "Count")));
        verifyNoInteractions(movements);
    }

    @Test
    void packageMustBelongToSameBusinessAndIngredient() {
        existingMilk("100");
        assertThrows(ResourceNotFoundException.class, () -> service.adjustStock(BUSINESS, ITEM,
                new StockAdjustmentRequest(StockMovementType.ADJUSTMENT_IN, BigDecimal.ONE, PACKAGE, "Count")));
        verifyNoInteractions(movements);
    }

    @Test
    void invalidMovementTypeAndBlankReasonAreRejected() {
        assertThrows(BusinessException.class, () -> service.adjustStock(BUSINESS, ITEM,
                new StockAdjustmentRequest(StockMovementType.PURCHASE, BigDecimal.ONE, null, "")));
        verifyNoInteractions(movements);
    }

    @Test
    void batchProductCannotHoldFinishedStock() {
        when(products.findByIdAndBusinessIdForUpdate(99L, BUSINESS))
                .thenReturn(Optional.of(Product.builder().id(99L).businessId(BUSINESS)
                        .name("Tea").trackingType(ProductTrackingType.BATCH_BASED).build()));
        assertThrows(BusinessException.class, () -> service.initializeInventory(BUSINESS,
                new InitializeInventoryRequest(InventoryItemType.PRODUCT, null, 99L,
                        new OpeningStockRequest(BigDecimal.ONE, BigDecimal.ONE, null), BigDecimal.ZERO)));
        verifyNoInteractions(movements);
    }

    @Test
    void authorizationIsCheckedBeforeAccessingInventory() {
        doThrow(new ResourceNotFoundException("Business not found"))
                .when(access).requireOwnedBusiness(BUSINESS);
        assertThrows(ResourceNotFoundException.class, () -> service.getInventoryItem(BUSINESS, ITEM));
        verifyNoInteractions(inventory);
    }

    @Test
    void disabledCacheReadsUseDatabase() {
        service.getInventorySummary(BUSINESS);
        verify(inventory).summarizeOperationalInventory(BUSINESS);
        verifyNoInteractions(inventoryCache);
    }

    @Test
    void enabledCacheSummaryChecksOwnershipBeforeCache() {
        ReflectionTestUtils.setField(service, "inventoryCacheReadsEnabled", true);
        InventorySummaryResponse cached = new InventorySummaryResponse(
                BUSINESS, 0L, 0L, 0L, 0L, 0L, BigDecimal.ZERO);
        when(inventoryCache.getInventorySummary(eq(BUSINESS), any())).thenReturn(cached);
        assertSame(cached, service.getInventorySummary(BUSINESS));
        InOrder order = inOrder(access, inventoryCache);
        order.verify(access).requireOwnedBusiness(BUSINESS);
        order.verify(inventoryCache).getInventorySummary(eq(BUSINESS), any());
        verifyNoInteractions(inventory);
    }

    @Test
    void unauthorizedReadCannotReachEnabledCache() {
        ReflectionTestUtils.setField(service, "inventoryCacheReadsEnabled", true);
        doThrow(new ResourceNotFoundException("Business not found"))
                .when(access).requireOwnedBusiness(BUSINESS);
        assertThrows(ResourceNotFoundException.class, () -> service.getInventoryItem(BUSINESS, ITEM));
        verifyNoInteractions(inventoryCache, inventory);
    }

    @Test
    void emptySummaryHasZeroCountsAndValue() {
        var result = service.getInventorySummary(BUSINESS);
        assertEquals(0L, result.totalInventoryItems());
        assertAmount("0", result.totalInventoryValue());
    }

    @Test
    void dateRangeIncludesFullIndianCalendarEndDate() {
        when(history.findMovements(eq(BUSINESS), isNull(), isNull(), any(), any(), any(Pageable.class)))
                .thenReturn(Page.empty());
        service.getStockMovements(BUSINESS, new StockMovementFilterRequest(
                null, null, LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 18), 0, 10));

        verify(history).findMovements(eq(BUSINESS), isNull(), isNull(),
                eq(Instant.parse("2026-12-17T18:30:00Z")),
                eq(Instant.parse("2026-12-18T18:30:00Z")), any(Pageable.class));
    }

    @Test
    void costPrecisionMatchesNumeric20Scale8() {
        InventoryCostCalculator cost = new InventoryCostCalculator();
        assertAmount("999999999999.12345678", cost.normalizeUnitCost(decimal("999999999999.12345678")));
        assertThrows(IllegalArgumentException.class,
                () -> cost.normalizeUnitCost(decimal("1000000000000")));
    }

    @Test
    void existingTrackingEnableIsIdempotentWithoutConfiguration() {
        existingMilk("100");
        var result = service.updateIngredientTracking(BUSINESS, MILK,
                new UpdateIngredientTrackingRequest(true, null, null, null)).orElseThrow();
        assertTrue(result.inventoryTrackingEnabled());
        verify(inventory, never()).saveAndFlush(any());
        verifyNoInteractions(movements);
    }

    @Test
    void firstEnableRequiresOpeningStock() {
        assertThrows(BusinessException.class, () -> service.updateIngredientTracking(BUSINESS, MILK,
                new UpdateIngredientTrackingRequest(true, null, null, null)));
        verifyNoInteractions(movements);
    }

    @Test
    void minimumStockUpdateDoesNotCreateMovement() {
        existingMilk("100");
        var result = service.updateMinimumStock(BUSINESS, ITEM,
                new UpdateMinimumStockRequest(decimal("200")));
        assertAmount("200", result.minimumStockLevel());
        assertTrue(result.lowStock());
        verifyNoInteractions(movements);
    }

    @Test
    void fractionOfPieceIsRejected() {
        when(products.findByIdAndBusinessIdForUpdate(99L, BUSINESS))
                .thenReturn(Optional.of(Product.builder().id(99L).businessId(BUSINESS)
                        .name("Cookies").trackingType(ProductTrackingType.QUANTITY_BASED).build()));
        assertThrows(BusinessException.class, () -> service.initializeInventory(BUSINESS,
                new InitializeInventoryRequest(InventoryItemType.PRODUCT, null, 99L,
                        new OpeningStockRequest(decimal("1.5"), BigDecimal.ONE, null), BigDecimal.ZERO)));
        verifyNoInteractions(movements);
    }

    @Test
    void uninitializedIngredientCanBeLookedUpWithoutAnInventoryRow() {
        assertTrue(service.getIngredientInventory(BUSINESS, MILK).isEmpty());
        verify(inventory, never()).saveAndFlush(any());
    }

    private InventoryItem existingMilk(String quantity) {
        milk.setInventoryTrackingEnabled(true);
        InventoryItem item = InventoryItem.builder().id(ITEM).businessId(BUSINESS)
                .itemType(InventoryItemType.INGREDIENT).ingredientId(MILK).baseUnit(BaseUnit.ML)
                .currentQuantity(decimal(quantity)).averageUnitCost(decimal("0.06000000"))
                .minimumStockLevel(decimal("1000")).build();
        when(inventory.findByIdAndBusinessId(ITEM, BUSINESS)).thenReturn(Optional.of(item));
        when(inventory.findByBusinessIdAndIngredientId(BUSINESS, MILK)).thenReturn(Optional.of(item));
        return item;
    }

    private static BigDecimal decimal(String s) {
        return new BigDecimal(s);
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, decimal(expected).compareTo(actual));
    }
}
