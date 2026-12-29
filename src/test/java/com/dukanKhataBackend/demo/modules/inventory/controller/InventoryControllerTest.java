package com.dukanKhataBackend.demo.modules.inventory.controller;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.config.SecurityConfig;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.*;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.*;
import com.dukanKhataBackend.demo.modules.inventory.enums.InventoryItemType;
import com.dukanKhataBackend.demo.modules.inventory.enums.StockMovementType;
import com.dukanKhataBackend.demo.modules.inventory.service.InventoryService;
import com.dukanKhataBackend.demo.security.SessionPrincipal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.http.HttpHeaders.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * MVC slice: runs actual HTTP routing, Spring Security, DTO validation and
 * response serialization. The service is mocked; no PostgreSQL or Redis needed.
 */
@WebMvcTest(controllers = InventoryController.class,
        properties = "app.cors.allowed-origins=http://localhost:3000")
@Import(SecurityConfig.class)
class InventoryControllerTest {
    @MockitoBean com.dukanKhataBackend.demo.modules.user.repository.UserRepository users;

    @org.junit.jupiter.api.BeforeEach
    void activeOwner() {
        when(users.findById(99L)).thenReturn(Optional.of(
                com.dukanKhataBackend.demo.modules.user.entity.User.builder().id(99L).build()));
    }


    private static final String BASE = "/api/v1/businesses/1/inventory";
    private static final String ITEMS = BASE + "/items";
    private static final String ITEM = ITEMS + "/20";
    private static final String TRACKING = BASE + "/ingredients/10/tracking";
    private static final String MOVEMENTS = BASE + "/movements";

    private static final String OPENING_JSON = """
            {
              "itemType": "INGREDIENT",
              "ingredientId": 10,
              "openingStock": {
                "quantity": 5,
                "totalCost": 300,
                "ingredientPackageId": 30
              },
              "minimumStockLevel": 1000
            }
            """;

    private static final String ADJUSTMENT_JSON = """
            {"movementType":"ADJUSTMENT_OUT","quantity":500,"reason":"Physical count"}
            """;

    @Autowired MockMvc mvc;
    @MockitoBean InventoryService service;

    // Initialization returns HTTP 201 and the existing response envelope.
    @Test
    void initializesInventory() throws Exception {
        when(service.initializeInventory(eq(1L), any())).thenReturn(item());

        mvc.perform(post(ITEMS).with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON).content(OPENING_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(20))
                .andExpect(jsonPath("$.data.currentQuantity").value(5000))
                .andExpect(jsonPath("$.data.inventoryTrackingEnabled").value(true));

        verify(service).initializeInventory(1L, new InitializeInventoryRequest(
                InventoryItemType.INGREDIENT, 10L, null,
                new OpeningStockRequest(number("5"), number("300"), 30L), number("1000")));
    }

    // Ingredient tracking updates use the actual ingredient ID.
    @Test
    void updatesTracking() throws Exception {
        when(service.updateIngredientTracking(eq(1L), eq(10L), any()))
                .thenReturn(Optional.of(item()));

        mvc.perform(patch(TRACKING).with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"inventoryTrackingEnabled":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inventoryTrackingEnabled").value(true));

        verify(service).updateIngredientTracking(1L, 10L,
                new UpdateIngredientTrackingRequest(true, null, null, null));
    }

    // Never-tracked ingredients do not require dummy inventory rows.
    @Test
    void disablingNeverTrackedIngredientReturnsSuccessfulNullData() throws Exception {
        when(service.updateIngredientTracking(eq(1L), eq(10L), any()))
                .thenReturn(Optional.empty());

        mvc.perform(patch(TRACKING).with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"inventoryTrackingEnabled":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").doesNotExist());

        verify(service).updateIngredientTracking(1L, 10L,
                new UpdateIngredientTrackingRequest(false, null, null, null));
    }

    // Adjustment delegates signed-direction decisions to the service.
    @Test
    void recordsManualAdjustment() throws Exception {
        when(service.adjustStock(eq(1L), eq(20L), any())).thenReturn(item());

        mvc.perform(post(ITEM + "/adjustments").with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON).content(ADJUSTMENT_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).adjustStock(1L, 20L, new StockAdjustmentRequest(
                StockMovementType.ADJUSTMENT_OUT, number("500"), null, "Physical count"));
    }

    // Wastage delegates to the dedicated loss operation.
    @Test
    void recordsWastage() throws Exception {
        when(service.recordStockLoss(eq(1L), eq(20L), any())).thenReturn(item());

        mvc.perform(post(ITEM + "/losses").with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"movementType":"WASTAGE","quantity":250,"reason":"Spillage"}
                                """))
                .andExpect(status().isOk());

        verify(service).recordStockLoss(1L, 20L, new StockLossRequest(
                StockMovementType.WASTAGE, number("250"), null, "Spillage"));
    }

    // Damage uses the same loss API, a different movement type.
    @Test
    void recordsDamage() throws Exception {
        when(service.recordStockLoss(eq(1L), eq(20L), any())).thenReturn(item());

        mvc.perform(post(ITEM + "/losses").with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"movementType":"DAMAGE","quantity":100,"reason":"Broken container"}
                                """))
                .andExpect(status().isOk());

        verify(service).recordStockLoss(1L, 20L, new StockLossRequest(
                StockMovementType.DAMAGE, number("100"), null, "Broken container"));
    }

    // Threshold changes have their own endpoint.
    @Test
    void updatesMinimumStock() throws Exception {
        when(service.updateMinimumStock(eq(1L), eq(20L), any())).thenReturn(item());

        mvc.perform(patch(ITEM + "/minimum-stock").with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"minimumStockLevel":1000}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.minimumStockLevel").value(1000));

        verify(service).updateMinimumStock(1L, 20L, new UpdateMinimumStockRequest(number("1000")));
    }

    // GET requests do not require a CSRF token.
    @Test
    void retrievesInventoryById() throws Exception {
        when(service.getInventoryItem(1L, 20L)).thenReturn(item());

        mvc.perform(get(ITEM).with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.businessId").value(1))
                .andExpect(jsonPath("$.data.ingredientId").value(10));

        verify(service).getInventoryItem(1L, 20L);
    }

    // Retrieve stock directly from its ingredient ID.
    @Test
    void retrievesInventoryByIngredientId() throws Exception {
        when(service.getIngredientInventory(1L, 10L)).thenReturn(Optional.of(item()));

        mvc.perform(get(BASE + "/ingredients/10").with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(20));

        verify(service).getIngredientInventory(1L, 10L);
    }

    // A valid uninitialized ingredient returns success with null data.
    @Test
    void missingIngredientStockIsNotAnError() throws Exception {
        when(service.getIngredientInventory(1L, 10L)).thenReturn(Optional.empty());

        mvc.perform(get(BASE + "/ingredients/10").with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    // Product ID is not confused with inventory ID.
    @Test
    void retrievesInventoryByProductId() throws Exception {
        when(service.getProductInventory(1L, 50L)).thenReturn(Optional.empty());

        mvc.perform(get(BASE + "/products/50").with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist());

        verify(service).getProductInventory(1L, 50L);
    }

    // The existing filter DTO supplies default pagination values.
    @Test
    void usesDefaultPagination() throws Exception {
        when(service.getInventory(eq(1L), any())).thenReturn(itemPage());

        mvc.perform(get(ITEMS).with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(20));

        verify(service).getInventory(1L,
                new InventoryFilterRequest(null, false, false, 0, 10, "id", "ASC"));
    }

    // Query parameters map to the existing filter record.
    @Test
    void forwardsInventoryFilters() throws Exception {
        when(service.getInventory(eq(1L), any())).thenReturn(itemPage());

        mvc.perform(get(ITEMS).with(owner())
                        .param("itemType", "INGREDIENT")
                        .param("lowStockOnly", "true")
                        .param("outOfStockOnly", "true")
                        .param("page", "2")
                        .param("size", "5")
                        .param("sortBy", "currentQuantity")
                        .param("sortDirection", "DESC"))
                .andExpect(status().isOk());

        verify(service).getInventory(1L, new InventoryFilterRequest(
                InventoryItemType.INGREDIENT, true, true, 2, 5, "currentQuantity", "DESC"));
    }

    // The dedicated low-stock route forces lowStockOnly = true.
    @Test
    void retrievesLowStock() throws Exception {
        when(service.getLowStockItems(eq(1L), any())).thenReturn(itemPage());

        mvc.perform(get(BASE + "/low-stock").with(owner())
                        .param("itemType", "PRODUCT")
                        .param("outOfStockOnly", "true"))
                .andExpect(status().isOk());

        verify(service).getLowStockItems(1L, new InventoryFilterRequest(
                InventoryItemType.PRODUCT, true, true, 0, 10, "id", "ASC"));
    }

    // Summary returns the existing operational aggregate DTO.
    @Test
    void retrievesSummary() throws Exception {
        when(service.getInventorySummary(1L)).thenReturn(
                new InventorySummaryResponse(1L, 1, 1, 0, 0, 0, number("300")));

        mvc.perform(get(BASE + "/summary").with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalInventoryItems").value(1))
                .andExpect(jsonPath("$.data.totalInventoryValue").value(300));

        verify(service).getInventorySummary(1L);
    }

    // History defaults do not invent a date range.
    @Test
    void retrievesMovementHistoryWithDefaults() throws Exception {
        when(service.getStockMovements(eq(1L), any())).thenReturn(movementPage());

        mvc.perform(get(MOVEMENTS).with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].movementType").value("OPENING_STOCK"));

        verify(service).getStockMovements(1L,
                new StockMovementFilterRequest(null, null, null, null, 0, 10));
    }

    // Dates are interpreted as ISO LocalDate before being passed to the service.
    @Test
    void forwardsMovementDateAndTypeFilters() throws Exception {
        when(service.getStockMovements(eq(1L), any())).thenReturn(movementPage());

        mvc.perform(get(MOVEMENTS).with(owner())
                        .param("inventoryItemId", "20")
                        .param("movementType", "OPENING_STOCK")
                        .param("startDate", "2026-12-01")
                        .param("endDate", "2026-12-18")
                        .param("page", "1").param("size", "12"))
                .andExpect(status().isOk());

        verify(service).getStockMovements(1L, new StockMovementFilterRequest(
                20L, StockMovementType.OPENING_STOCK,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 18), 1, 12));
    }

    // Retrieve a movement using its own ID.
    @Test
    void retrievesMovementById() throws Exception {
        when(service.getStockMovement(1L, 40L)).thenReturn(movement());

        mvc.perform(get(MOVEMENTS + "/40").with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(40))
                .andExpect(jsonPath("$.data.quantityAfter").value(5000));
    }

    // Authentication is mandatory for reads.
    @Test
    void rejectsAnonymousRead() throws Exception {
        mvc.perform(get(ITEMS))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
        verifyNoInteractions(service);
    }

    // Even with a valid CSRF token, anonymous writes are forbidden by authentication.
    @Test
    void rejectsAnonymousWrite() throws Exception {
        mvc.perform(post(ITEMS).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON).content(OPENING_JSON))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    // A logged-in session still requires a CSRF token on POST.
    @Test
    void rejectsWriteWithoutCsrf() throws Exception {
        mvc.perform(post(ITEMS).with(owner())
                        .contentType(APPLICATION_JSON).content(OPENING_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
        verifyNoInteractions(service);
    }

    // PATCH is protected against invalid CSRF tokens as well.
    @Test
    void rejectsInvalidCsrfForTrackingPatch() throws Exception {
        mvc.perform(patch(TRACKING).with(owner()).with(csrf().asHeader().useInvalidToken())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"inventoryTrackingEnabled":false}
                                """))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    // Invalid business IDs are rejected in controller method validation.
    @Test
    void rejectsNonPositiveBusinessId() throws Exception {
        mvc.perform(get("/api/v1/businesses/0/inventory/items").with(owner()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // Invalid inventory item IDs do not reach the service.
    @Test
    void rejectsNonPositiveInventoryId() throws Exception {
        mvc.perform(get(ITEMS + "/0").with(owner()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // Request body validation blocks invalid opening quantity.
    @Test
    void rejectsNegativeOpeningStock() throws Exception {
        mvc.perform(post(ITEMS).with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON)
                        .content(OPENING_JSON.replace("\"quantity\": 5", "\"quantity\": -5")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // Opening stock cannot specify two item references.
    @Test
    void rejectsAmbiguousInventoryReferences() throws Exception {
        mvc.perform(post(ITEMS).with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON)
                        .content(OPENING_JSON.replace("\"ingredientId\": 10,", "\"ingredientId\": 10, \"productId\": 50,")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // Adjustment endpoints cannot perform a purchase.
    @Test
    void rejectsDisallowedAdjustmentType() throws Exception {
        mvc.perform(post(ITEM + "/adjustments").with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON)
                        .content(ADJUSTMENT_JSON.replace("ADJUSTMENT_OUT", "PURCHASE")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // A loss requires a nonblank reason.
    @Test
    void rejectsBlankLossReason() throws Exception {
        mvc.perform(post(ITEM + "/losses").with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"movementType":"DAMAGE","quantity":10,"reason":" "}
                                """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // Page sizes are capped before reaching the database.
    @Test
    void rejectsOversizedPage() throws Exception {
        mvc.perform(get(ITEMS).with(owner()).param("size", "101"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // Sorting is whitelist validated.
    @Test
    void rejectsUnsupportedSortField() throws Exception {
        mvc.perform(get(ITEMS).with(owner()).param("sortBy", "passwordHash"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // Invalid enum values fail input conversion.
    @Test
    void rejectsInvalidInventoryType() throws Exception {
        mvc.perform(get(ITEMS).with(owner()).param("itemType", "OTHER"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // Malformed dates fail before the service is called.
    @Test
    void rejectsMalformedMovementDate() throws Exception {
        mvc.perform(get(MOVEMENTS).with(owner()).param("startDate", "18-12-2026"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    // The existing service owns cross-field date validation.
    @Test
    void mapsInvalidDateRangeBusinessFailure() throws Exception {
        when(service.getStockMovements(eq(1L), any()))
                .thenThrow(new BusinessException("End date cannot be before start date"));

        mvc.perform(get(MOVEMENTS).with(owner())
                        .param("startDate", "2026-12-18")
                        .param("endDate", "2026-12-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    // Ownership denial from the service maps to 404, not a resource leak.
    @Test
    void mapsForeignBusinessDenial() throws Exception {
        when(service.getInventoryItem(1L, 20L))
                .thenThrow(new ResourceNotFoundException("Inventory item not found"));

        mvc.perform(get(ITEM).with(owner()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    // Duplicate initialization maps to HTTP 409.
    @Test
    void mapsDuplicateInventoryConflict() throws Exception {
        when(service.initializeInventory(eq(1L), any()))
                .thenThrow(new DuplicateResourceException("Ingredient inventory already exists"));

        mvc.perform(post(ITEMS).with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON).content(OPENING_JSON))
                .andExpect(status().isConflict());
    }

    // Business validation failures (including insufficient stock) map to 400.
    @Test
    void mapsInsufficientStock() throws Exception {
        when(service.adjustStock(eq(1L), eq(20L), any()))
                .thenThrow(new BusinessException("Insufficient stock"));

        mvc.perform(post(ITEM + "/adjustments").with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON).content(ADJUSTMENT_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Insufficient stock"));
    }

    // Inventory optimistic locking conflicts have a safe retry message.
    @Test
    void mapsOptimisticLockConflict() throws Exception {
        when(service.adjustStock(eq(1L), eq(20L), any()))
                .thenThrow(new OptimisticLockingFailureException("internal version details"));

        mvc.perform(post(ITEM + "/adjustments").with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON).content(ADJUSTMENT_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Inventory has changed. Refresh the data and try again."));
    }

    // The existing global handler still handles pessimistic lock failures.
    @Test
    void mapsPessimisticLockConflict() throws Exception {
        when(service.adjustStock(eq(1L), eq(20L), any()))
                .thenThrow(new PessimisticLockingFailureException("lock timeout details"));

        mvc.perform(post(ITEM + "/adjustments").with(owner()).with(csrf().asHeader())
                        .contentType(APPLICATION_JSON).content(ADJUSTMENT_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
    }

    // Frontend credentialed preflight follows the existing CORS configuration.
    @Test
    void allowsConfiguredFrontendOrigin() throws Exception {
        mvc.perform(options(ITEM + "/adjustments")
                        .header(ORIGIN, "http://localhost:3000")
                        .header(ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(ACCESS_CONTROL_REQUEST_HEADERS, "content-type,x-csrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"))
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    // No destructive inventory deletion route exists.
    @Test
    void doesNotExposeDeleteInventory() throws Exception {
        mvc.perform(delete(ITEM).with(owner()).with(csrf().asHeader()))
                .andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(service);
    }

    private static RequestPostProcessor owner() {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                new SessionPrincipal(99L, "owner@example.test"),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_OWNER"))));
    }

    private static InventoryItemResponse item() {
        return new InventoryItemResponse(
                20L, 1L, InventoryItemType.INGREDIENT, 10L, null,
                "Milk", BaseUnit.ML, true, true,
                number("5000"), number("0.06000000"), number("1000"), number("300"),
                false, false, 0L, Instant.parse("2026-12-18T00:00:00Z"),
                Instant.parse("2026-12-18T00:00:00Z"));
    }

    private static StockMovementResponse movement() {
        return new StockMovementResponse(
                40L, 1L, 20L, "Milk", StockMovementType.OPENING_STOCK,
                BaseUnit.ML, number("5000"), number("0"), number("5000"),
                number("0.06000000"), number("300"), true,
                null, null, null, Instant.parse("2026-12-18T00:00:00Z"));
    }

    private static InventoryPageResponse<InventoryItemResponse> itemPage() {
        return new InventoryPageResponse<>(List.of(item()), 0, 10, 1, 1, true, true, false, false);
    }

    private static InventoryPageResponse<StockMovementResponse> movementPage() {
        return new InventoryPageResponse<>(List.of(movement()), 0, 10, 1, 1, true, true, false, false);
    }

    private static BigDecimal number(String value) {
        return new BigDecimal(value);
    }
}
