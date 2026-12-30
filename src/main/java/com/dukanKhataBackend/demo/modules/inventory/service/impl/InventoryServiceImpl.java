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
import com.dukanKhataBackend.demo.modules.inventory.calculation.InventoryCostCalculator;
import com.dukanKhataBackend.demo.modules.inventory.calculation.InventoryQuantityCalculator;
import com.dukanKhataBackend.demo.modules.inventory.calculation.StockCalculationEngine;
import com.dukanKhataBackend.demo.modules.inventory.calculation.StockCalculationResult;
import com.dukanKhataBackend.demo.modules.inventory.dto.request.*;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.*;
import com.dukanKhataBackend.demo.modules.inventory.entity.InventoryItem;
import com.dukanKhataBackend.demo.modules.inventory.entity.StockMovement;
import com.dukanKhataBackend.demo.modules.inventory.enums.InventoryItemType;
import com.dukanKhataBackend.demo.modules.inventory.enums.StockMovementType;
import com.dukanKhataBackend.demo.modules.inventory.mapper.InventoryItemMapper;
import com.dukanKhataBackend.demo.modules.inventory.mapper.StockMovementMapper;
import com.dukanKhataBackend.demo.modules.inventory.repository.InventoryItemRepository;
import com.dukanKhataBackend.demo.modules.inventory.repository.StockMovementHistoryQuery;
import com.dukanKhataBackend.demo.modules.inventory.repository.StockMovementRepository;
import com.dukanKhataBackend.demo.modules.inventory.service.InventoryItemDetailsResolver;
import com.dukanKhataBackend.demo.modules.inventory.service.InventoryItemDetailsResolver.Details;
import com.dukanKhataBackend.demo.modules.inventory.service.InventoryService;
import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;
import com.dukanKhataBackend.demo.modules.product.repository.ProductRepository;
import com.dukanKhataBackend.demo.modules.recipe.security.RecipeBusinessAccess;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InventoryServiceImpl implements InventoryService {

    // Business date boundaries for the current India-focused application.
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    private final RecipeBusinessAccess businessAccess;
    private final InventoryItemRepository inventoryRepository;
    private final StockMovementRepository movementRepository;
    private final StockMovementHistoryQuery historyQuery;
    private final IngredientRepository ingredientRepository;
    private final IngredientPackageRepository packageRepository;
    private final ProductRepository productRepository;
    private final IngredientCacheService ingredientCacheService;
    private final InventoryItemDetailsResolver detailsResolver;
    private final InventoryItemMapper itemMapper;
    private final StockMovementMapper movementMapper;
    private final InventoryQuantityCalculator quantityCalculator;
    private final InventoryCostCalculator costCalculator;
    private final StockCalculationEngine calculationEngine;
    private final Validator validator;
    private final InventoryCacheService inventoryCacheService;

    // Allow a database-only fallback for inventory reads during rollout.
    @Value("${app.inventory.cache.reads-enabled:false}")
    private boolean inventoryCacheReadsEnabled;

    // Initialize an ingredient or quantity-based product exactly once.
    @Override
    @Transactional
    public InventoryItemResponse initializeInventory(
            Long businessId, InitializeInventoryRequest request) {

        businessAccess.lockActiveBusiness(businessId);
        validate(request);

        if (request.itemType() == InventoryItemType.INGREDIENT) {
            Ingredient ingredient = requireIngredient(businessId, request.ingredientId());
            requireActiveIngredient(ingredient);
            if (inventoryRepository.existsByBusinessIdAndIngredientId(
                    businessId, ingredient.getId())) {
                throw new DuplicateResourceException("Ingredient inventory already exists");
            }

            InventoryItem item = createInventory(
                    businessId, InventoryItemType.INGREDIENT, ingredient.getId(), null,
                    ingredient.getBaseUnit(), request.openingStock(), request.minimumStockLevel());
            setTracking(ingredient, true);
            return invalidateAfterMutation(businessId, response(item, detailsResolver.fromIngredient(ingredient)));
        }

        Product product = requireProductForUpdate(businessId, request.productId());
        requireEligibleProduct(product);
        if (inventoryRepository.existsByBusinessIdAndProductId(businessId, product.getId())) {
            throw new DuplicateResourceException("Product inventory already exists");
        }

        InventoryItem item = createInventory(
                businessId, InventoryItemType.PRODUCT, null, product.getId(),
                BaseUnit.PIECE, request.openingStock(), request.minimumStockLevel());
        return invalidateAfterMutation(businessId, response(item, detailsResolver.fromProduct(product)));
    }

    // Enable, pause or resume ingredient tracking.
    @Override
    @Transactional
    public Optional<InventoryItemResponse> updateIngredientTracking(
            Long businessId, Long ingredientId, UpdateIngredientTrackingRequest request) {

        businessAccess.lockActiveBusiness(businessId);
        validate(request);
        Ingredient ingredient = requireIngredient(businessId, ingredientId);

        Optional<InventoryItem> existing =
                inventoryRepository.findByBusinessIdAndIngredientId(businessId, ingredientId);

        if (!request.inventoryTrackingEnabled()) {
            // No new zero-balance item or movement is created on disable.
            setTracking(ingredient, false);
            return invalidateAfterMutation(businessId, existing.map(item -> response(item, detailsResolver.fromIngredient(ingredient))));
        }

        requireActiveIngredient(ingredient);

        if (existing.isEmpty()) {
            if (request.openingStock() == null) {
                throw new BusinessException("Opening stock is required when enabling tracking for the first time");
            }
            BigDecimal minimum = request.minimumStockLevel() == null
                    ? BigDecimal.ZERO : request.minimumStockLevel();

            InventoryItem item = createInventory(
                    businessId, InventoryItemType.INGREDIENT, ingredientId, null,
                    ingredient.getBaseUnit(), request.openingStock(), minimum);
            setTracking(ingredient, true);
            return invalidateAfterMutation(businessId, Optional.of(response(item, detailsResolver.fromIngredient(ingredient))));
        }

        InventoryItem item = existing.orElseThrow();
        if (ingredient.isInventoryTrackingEnabled()) {
            // Do not silently apply a second opening stock request.
            if (request.openingStock() != null || request.minimumStockLevel() != null) {
                throw new BusinessException(
                        "Tracking is already enabled. Use stock adjustment or minimum-stock update");
            }
            return invalidateAfterMutation(businessId, Optional.of(response(item, detailsResolver.fromIngredient(ingredient))));
        }

        if (request.openingStock() == null) {
            throw new BusinessException("Provide the actual stock count and cost before resuming tracking");
        }

        reconcileResumedStock(item, request.openingStock(), request.reason());

        if (request.minimumStockLevel() != null) {
            item.setMinimumStockLevel(normalize(request.minimumStockLevel(), item.getBaseUnit()));
        }
        InventoryItem saved = inventoryRepository.saveAndFlush(item);
        setTracking(ingredient, true);
        return invalidateAfterMutation(businessId, Optional.of(response(saved, detailsResolver.fromIngredient(ingredient))));
    }

    // Correct stock at the existing weighted-average cost.
    @Override
    @Transactional
    public InventoryItemResponse adjustStock(
            Long businessId, Long inventoryItemId, StockAdjustmentRequest request) {

        businessAccess.lockActiveBusiness(businessId);
        validate(request);
        InventoryItem item = requireItem(businessId, inventoryItemId);
        Details details = requireOperationalItem(item);
        BigDecimal quantity = resolveQuantity(item, request.quantity(), request.ingredientPackageId());

        StockCalculationResult calculation = calculate(() ->
                request.movementType() == StockMovementType.ADJUSTMENT_IN
                        ? calculationEngine.calculateAdjustmentIn(
                                item.getCurrentQuantity(), item.getAverageUnitCost(), quantity, item.getBaseUnit())
                        : calculationEngine.calculateAdjustmentOut(
                                item.getCurrentQuantity(), item.getAverageUnitCost(), quantity, item.getBaseUnit()));

        InventoryItem updatedItem = applyMovement(
                item, calculation, request.movementType(), request.reason().strip());
        return invalidateAfterMutation(businessId, response(updatedItem, details));
    }

    // Wastage and damage always deduct stock.
    @Override
    @Transactional
    public InventoryItemResponse recordStockLoss(
            Long businessId, Long inventoryItemId, StockLossRequest request) {

        businessAccess.lockActiveBusiness(businessId);
        validate(request);
        InventoryItem item = requireItem(businessId, inventoryItemId);
        Details details = requireOperationalItem(item);
        BigDecimal quantity = resolveQuantity(item, request.quantity(), request.ingredientPackageId());
        StockCalculationResult calculation = calculate(() ->
                calculationEngine.calculateStockOut(
                        item.getCurrentQuantity(), item.getAverageUnitCost(), quantity, item.getBaseUnit()));

        InventoryItem updatedItem = applyMovement(
                item, calculation, request.movementType(), request.reason().strip());
        return invalidateAfterMutation(businessId, response(updatedItem, details));
    }

    // Changing a threshold is not a stock movement.
    @Override
    @Transactional
    public InventoryItemResponse updateMinimumStock(
            Long businessId, Long inventoryItemId, UpdateMinimumStockRequest request) {

        businessAccess.lockActiveBusiness(businessId);
        validate(request);
        InventoryItem item = requireItem(businessId, inventoryItemId);
        Details details = requireOperationalItem(item);
        item.setMinimumStockLevel(normalize(request.minimumStockLevel(), item.getBaseUnit()));
        return invalidateAfterMutation(businessId, response(inventoryRepository.saveAndFlush(item), details));
    }

    private <T> T invalidateAfterMutation(Long businessId, T result) {
        inventoryCacheService.evictInventoryCaches(businessId);
        return result;
    }

    // Read one item: paused and archived historical items remain visible.
    @Override
    public InventoryItemResponse getInventoryItem(Long businessId, Long inventoryItemId) {
        businessAccess.requireOwnedBusiness(businessId);
        if (inventoryCacheReadsEnabled) {
            return inventoryCacheService.getInventoryItem(businessId, inventoryItemId,
                    () -> loadInventoryItem(businessId, inventoryItemId));
        }
        return loadInventoryItem(businessId, inventoryItemId);
    }

    private InventoryItemResponse loadInventoryItem(Long businessId, Long inventoryItemId) {
        InventoryItem item = requireItem(businessId, inventoryItemId);
        return response(item, detailsResolver.resolve(businessId, List.of(item)).get(item.getId()));
    }

    // Lookup by the master-data ID, useful from the existing recipe/product UI.
    @Override
    public Optional<InventoryItemResponse> getIngredientInventory(
            Long businessId, Long ingredientId) {
        businessAccess.requireOwnedBusiness(businessId);
        Ingredient ingredient = requireIngredient(businessId, ingredientId);
        return inventoryRepository.findByBusinessIdAndIngredientId(businessId, ingredientId)
                .map(item -> response(item, detailsResolver.fromIngredient(ingredient)));
    }

    @Override
    public Optional<InventoryItemResponse> getProductInventory(
            Long businessId, Long productId) {
        businessAccess.requireOwnedBusiness(businessId);
        Product product = productRepository.findByIdAndBusinessId(productId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        return inventoryRepository.findByBusinessIdAndProductId(businessId, productId)
                .map(item -> response(item, detailsResolver.fromProduct(product)));
    }

    // List and filter stock in the database, then map the page.
    @Override
    public InventoryPageResponse<InventoryItemResponse> getInventory(
            Long businessId, InventoryFilterRequest filter) {

        businessAccess.requireOwnedBusiness(businessId);
        InventoryFilterRequest selected = filter == null
                ? new InventoryFilterRequest(null, null, null, null, null, null, null)
                : filter;
        validate(selected);

        if (inventoryCacheReadsEnabled) {
            return inventoryCacheService.getInventoryList(businessId, selected,
                    () -> loadInventoryPage(businessId, selected));
        }
        return loadInventoryPage(businessId, selected);
    }

    private InventoryPageResponse<InventoryItemResponse> loadInventoryPage(
            Long businessId, InventoryFilterRequest selected) {
        Sort.Direction direction = Sort.Direction.fromString(selected.sortDirection());
        Sort sort = Sort.by(direction, selected.sortBy());
        if (!"id".equals(selected.sortBy())) {
            sort = sort.and(Sort.by(direction, "id"));
        }
        Pageable pageable = page(selected.page(), selected.size(), sort);

        Page<InventoryItem> rows = inventoryRepository.findFilteredInventory(
                businessId, selected.itemType(), selected.lowStockOnly(),
                selected.outOfStockOnly(), pageable);

        Map<Long, Details> details = detailsResolver.resolve(businessId, rows.getContent());
        return itemMapper.toPageResponse(rows, item -> response(item, details.get(item.getId())));
    }

    @Override
    public InventoryPageResponse<InventoryItemResponse> getLowStockItems(
            Long businessId, InventoryFilterRequest filter) {

        InventoryFilterRequest selected = filter == null
                ? new InventoryFilterRequest(null, true, false, null, null, null, null)
                : new InventoryFilterRequest(filter.itemType(), true, filter.outOfStockOnly(),
                filter.page(), filter.size(), filter.sortBy(), filter.sortDirection());

        businessAccess.requireOwnedBusiness(businessId);
        validate(selected);
        if (inventoryCacheReadsEnabled) {
            return inventoryCacheService.getLowStockItems(businessId, selected,
                    () -> loadInventoryPage(businessId, selected));
        }
        return loadInventoryPage(businessId, selected);
    }

    // Operational summary excludes paused, archived and batch-based items.
    @Override
    public InventorySummaryResponse getInventorySummary(Long businessId) {
        businessAccess.requireOwnedBusiness(businessId);

        if (inventoryCacheReadsEnabled) {
            return inventoryCacheService.getInventorySummary(businessId,
                    () -> loadInventorySummary(businessId));
        }
        return loadInventorySummary(businessId);
    }

    private InventorySummaryResponse loadInventorySummary(Long businessId) {
        long ingredients = 0;
        long products = 0;
        long lowStock = 0;
        long outOfStock = 0;
        BigDecimal value = BigDecimal.ZERO;

        for (InventoryItemRepository.InventoryTotals totals :
                inventoryRepository.summarizeOperationalInventory(businessId)) {
            if (totals.getItemType() == InventoryItemType.INGREDIENT) {
                ingredients = totals.getItemCount();
            } else {
                products = totals.getItemCount();
            }
            lowStock += totals.getLowStockCount();
            outOfStock += totals.getOutOfStockCount();
            value = value.add(totals.getTotalValue());
        }

        return new InventorySummaryResponse(businessId, ingredients + products,
                ingredients, products, lowStock, outOfStock,
                value.setScale(2, RoundingMode.HALF_UP));
    }

    // Paginated movement history with optional type, item and date filters.
    @Override
    public InventoryPageResponse<StockMovementResponse> getStockMovements(
            Long businessId, StockMovementFilterRequest filter) {

        businessAccess.requireOwnedBusiness(businessId);
        StockMovementFilterRequest selected = filter == null
                ? new StockMovementFilterRequest(null, null, null, null, null, null)
                : filter;
        validate(selected);

        if (selected.inventoryItemId() != null) {
            requireItem(businessId, selected.inventoryItemId());
        }

        Instant start = dayStart(selected.startDate());
        // User's end date is inclusive; SQL uses an exclusive next-day boundary.
        LocalDate endDate = selected.endDate();
        if (endDate != null) {
            dayStart(endDate); // Validate before adding a day.
        }
        Instant end = endDate == null ? null
                : endDate.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant();

        Pageable pageable = page(selected.page(), selected.size(), Sort.unsorted());
        Page<StockMovement> rows = historyQuery.findMovements(
                businessId, selected.inventoryItemId(), selected.movementType(), start, end, pageable);

        List<Long> ids = rows.getContent().stream()
                .map(StockMovement::getInventoryItemId).distinct().toList();
        List<InventoryItem> items = ids.isEmpty() ? List.of()
                : inventoryRepository.findAllByBusinessIdAndIdIn(businessId, ids);
        Map<Long, Details> details = detailsResolver.resolve(businessId, items);

        return movementMapper.toPageResponse(rows, movement -> {
            Details detail = details.get(movement.getInventoryItemId());
            if (detail == null) {
                throw new ResourceNotFoundException("Movement inventory item not found");
            }
            return movementMapper.toResponse(movement, detail.name());
        });
    }

    @Override
    public StockMovementResponse getStockMovement(Long businessId, Long movementId) {
        businessAccess.requireOwnedBusiness(businessId);
        StockMovement movement = movementRepository.findByIdAndBusinessId(movementId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Stock movement not found"));
        InventoryItem item = requireItem(businessId, movement.getInventoryItemId());
        Details details = detailsResolver.resolve(businessId, List.of(item)).get(item.getId());
        return movementMapper.toResponse(movement, details.name());
    }

    // Internal write helpers

    private InventoryItem createInventory(
            Long businessId, InventoryItemType type, Long ingredientId, Long productId,
            BaseUnit unit, OpeningStockRequest opening, BigDecimal minimum) {

        InventoryItem item = InventoryItem.builder()
                .businessId(businessId)
                .itemType(type)
                .ingredientId(ingredientId)
                .productId(productId)
                .baseUnit(unit)
                .currentQuantity(normalize(BigDecimal.ZERO, unit))
                .averageUnitCost(costCalculator.zeroUnitCost())
                .minimumStockLevel(normalize(minimum, unit))
                .build();

        BigDecimal openingQuantity = resolveQuantity(item, opening.quantity(), opening.ingredientPackageId());
        StockCalculationResult calculation = calculate(() ->
                calculationEngine.calculateOpeningStock(openingQuantity, opening.totalCost(), unit));

        return applyMovement(item, calculation, StockMovementType.OPENING_STOCK, null);
    }

    private void reconcileResumedStock(
            InventoryItem item, OpeningStockRequest opening, String reason) {

        BigDecimal actual = resolveQuantity(item, opening.quantity(), opening.ingredientPackageId());
        BigDecimal difference = actual.subtract(item.getCurrentQuantity());

        // When the previous balance was zero, the newly counted stock may have a new acquisition cost.
        boolean newCostFromEmpty = item.getCurrentQuantity().signum() == 0 && actual.signum() > 0;

        // A retained non-zero balance cannot be silently revalued by a quantity-only adjustment.
        if (!newCostFromEmpty && opening.totalCost().compareTo(
                costCalculator.calculateStockValue(actual, item.getAverageUnitCost())) != 0) {
            throw new BusinessException("Resumed stock cost must match its value at the stored average cost");
        }

        if (difference.signum() == 0) {
            return;
        }
        if (reason == null || reason.isBlank()) {
            throw new BusinessException("A reconciliation reason is required when resuming with a different quantity");
        }

        StockCalculationResult calculation;
        StockMovementType type;

        if (difference.signum() > 0) {
            type = StockMovementType.ADJUSTMENT_IN;
            calculation = calculate(() -> newCostFromEmpty
                    ? calculationEngine.calculateStockIn(item.getCurrentQuantity(),
                        item.getAverageUnitCost(), difference, opening.totalCost(), item.getBaseUnit())
                    : calculationEngine.calculateAdjustmentIn(item.getCurrentQuantity(),
                        item.getAverageUnitCost(), difference, item.getBaseUnit()));
        } else {
            type = StockMovementType.ADJUSTMENT_OUT;
            calculation = calculate(() -> calculationEngine.calculateAdjustmentOut(
                    item.getCurrentQuantity(), item.getAverageUnitCost(),
                    difference.abs(), item.getBaseUnit()));
        }
        applyMovement(item, calculation, type, reason.strip());
    }

    private InventoryItem applyMovement(
            InventoryItem item, StockCalculationResult calculation,
            StockMovementType type, String reason) {

        // Detect mismatched calculation direction or stale starting quantities.
        if (calculation.quantityBefore().compareTo(item.getCurrentQuantity()) != 0
                || calculation.averageUnitCostBefore().compareTo(item.getAverageUnitCost()) != 0) {
            throw new BusinessException("Stock changed before the movement could be saved");
        }
        if (calculation.hasMovement() && type.isStockIn() != calculation.isStockIn()) {
            throw new BusinessException("Movement direction does not match the calculated stock change");
        }

        item.setCurrentQuantity(calculation.quantityAfter());
        item.setAverageUnitCost(calculation.averageUnitCostAfter());

        // Flush to obtain the generated ID/version and detect conflicts before returning.
        InventoryItem saved = inventoryRepository.saveAndFlush(item);

        // The schema forbids zero movements; a zero opening balance creates only an item.
        if (calculation.hasMovement()) {
            StockMovement movement = StockMovement.builder()
                    .businessId(saved.getBusinessId())
                    .inventoryItemId(saved.getId())
                    .movementType(type)
                    .baseUnit(saved.getBaseUnit())
                    .quantity(calculation.movementQuantity())
                    .quantityBefore(calculation.quantityBefore())
                    .quantityAfter(calculation.quantityAfter())
                    .unitCost(calculation.movementUnitCost())
                    .movementAmount(calculation.movementValue())
                    .reason(reason)
                    .build();

            // Same transaction: any failure rolls back both balance and movement.
            movementRepository.save(movement);
        }
        return saved;
    }

    private void setTracking(Ingredient ingredient, boolean enabled) {
        if (ingredient.isInventoryTrackingEnabled() != enabled) {
            ingredient.setInventoryTrackingEnabled(enabled);
            ingredientRepository.saveAndFlush(ingredient);
            ingredientCacheService.evictIngredientCaches(
                    ingredient.getBusinessId(), ingredient.getId());
        }
    }

    private BigDecimal resolveQuantity(
            InventoryItem item, BigDecimal quantity, Long packageId) {

        if (packageId == null) {
            return normalize(quantity, item.getBaseUnit());
        }
        if (item.getItemType() != InventoryItemType.INGREDIENT) {
            throw new BusinessException("Only ingredient inventory can use an ingredient package");
        }

        IngredientPackage ingredientPackage = packageRepository
                .findByIdAndBusinessIdAndIngredientIdAndActiveTrue(
                        packageId, item.getBusinessId(), item.getIngredientId())
                .orElseThrow(() -> new ResourceNotFoundException("Active ingredient package not found"));

        return calculate(() -> quantityCalculator.convertPackageQuantity(
                quantity, ingredientPackage.getQuantityPerPackage(),
                ingredientPackage.getBaseUnit(), item.getBaseUnit()));
    }

    // Authorization and validation helpers

    private Ingredient requireIngredient(Long businessId, Long ingredientId) {
        return ingredientRepository.findByIdAndBusinessId(ingredientId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Ingredient not found"));
    }

    private Product requireProductForUpdate(Long businessId, Long productId) {
        return productRepository.findByIdAndBusinessIdForUpdate(productId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
    }

    private InventoryItem requireItem(Long businessId, Long inventoryItemId) {
        return inventoryRepository.findByIdAndBusinessId(inventoryItemId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory item not found"));
    }

    private void requireActiveIngredient(Ingredient ingredient) {
        if (!ingredient.isActive()) {
            throw new BusinessException("Ingredient is not active");
        }
    }

    private void requireEligibleProduct(Product product) {
        String inventoryPolicy = product.getInventoryPolicy();
        boolean tracksFinishedStock = product.getTrackingType() == ProductTrackingType.QUANTITY_BASED
                && (inventoryPolicy == null || "PRODUCT_STOCK".equals(inventoryPolicy));
        if (!product.isActive() || !tracksFinishedStock) {
            throw new BusinessException("Only active quantity-based products can hold inventory");
        }
    }

    private Details requireOperationalItem(InventoryItem item) {
        Details details;
        if (item.getItemType() == InventoryItemType.INGREDIENT) {
            details = detailsResolver.fromIngredient(
                    requireIngredient(item.getBusinessId(), item.getIngredientId()));
        } else {
            Product product = requireProductForUpdate(item.getBusinessId(), item.getProductId());
            details = detailsResolver.fromProduct(product);
        }

        if (!details.operational()) {
            throw new BusinessException("Inventory tracking is disabled or the item is inactive");
        }
        return details;
    }

    private InventoryItemResponse response(InventoryItem item, Details details) {
        return itemMapper.toResponse(item, details.name(), details.trackingEnabled(), details.active());
    }

    private void validate(Object request) {
        if (request == null) {
            throw new BusinessException("Inventory request is required");
        }

        // Also enforce the DTO constraints for calls originating outside REST controllers.
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            String message = violations.stream()
                    .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .sorted()
                    .findFirst()
                    .orElse("Invalid inventory request");
            throw new BusinessException(message);
        }
    }

    private BigDecimal normalize(BigDecimal quantity, BaseUnit unit) {
        return calculate(() -> quantityCalculator.normalizeBaseQuantity(quantity, unit));
    }

    private <T> T calculate(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(exception.getMessage());
        }
    }

    private Pageable page(int number, int size, Sort sort) {
        Pageable pageable = PageRequest.of(number, size, sort);
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw new BusinessException("Requested page offset is too large");
        }
        return pageable;
    }

    private Instant dayStart(LocalDate date) {
        if (date == null) {
            return null;
        }
        if (date.getYear() < 1 || date.getYear() > 9999) {
            throw new BusinessException("Date must be between years 1 and 9999");
        }
        return date.atStartOfDay(BUSINESS_ZONE).toInstant();
    }
}
