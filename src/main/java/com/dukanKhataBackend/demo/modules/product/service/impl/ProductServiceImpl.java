package com.dukanKhataBackend.demo.modules.product.service.impl;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.modules.business.entity.Business;
import com.dukanKhataBackend.demo.modules.business.service.BusinessService;
import com.dukanKhataBackend.demo.modules.inventory.cache.InventoryCacheService;
import com.dukanKhataBackend.demo.modules.product.cache.ProductCacheService;
import com.dukanKhataBackend.demo.modules.product.dto.request.CreateProductRequest;
import com.dukanKhataBackend.demo.modules.product.dto.request.UpdateProductRequest;
import com.dukanKhataBackend.demo.modules.product.dto.response.ProductResponse;
import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;
import com.dukanKhataBackend.demo.modules.product.mapper.ProductMapper;
import com.dukanKhataBackend.demo.modules.product.repository.ProductRepository;
import com.dukanKhataBackend.demo.modules.product.service.ProductService;
import com.dukanKhataBackend.demo.modules.recipe.cache.RecipeCacheService;
import com.dukanKhataBackend.demo.modules.recipe.repository.ProductRecipeRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Manages a business's products and validates how each product uses inventory. */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;

    private final ProductMapper productMapper;

    private final BusinessService businessService;

    private final InventoryCacheService inventoryCacheService;
    private final ProductCacheService productCacheService;

    private final RecipeCacheService recipeCacheService;

    private final ProductRecipeRepository productRecipeRepository;

    private final JdbcTemplate jdbc;

    private void configureInventoryPolicy(
            Product product,
            String requestedPolicy,
            BigDecimal estimatedUnitCost,
            Map<Long, BigDecimal> recipeIngredients) {
        boolean batchBased = product.getTrackingType() == ProductTrackingType.BATCH_BASED;
        String previousPolicy = product.getInventoryPolicy();
        if (requestedPolicy == null && previousPolicy != null) {
            // Older clients omit the inventory policy when editing a product.
            return;
        }

        String policy = requestedPolicy;
        if (policy == null) {
            policy = batchBased ? "RECIPE_BASED" : "PRODUCT_STOCK";
        }

        boolean recipeBased = "RECIPE_BASED".equals(policy);
        boolean validPolicy =
                List.of("PRODUCT_STOCK", "RECIPE_BASED", "NO_TRACKING").contains(policy);
        if (!validPolicy
                || (batchBased && !recipeBased)
                || (estimatedUnitCost != null && !"NO_TRACKING".equals(policy))) {
            throw new BusinessException("Invalid inventory or cost option");
        }

        boolean usesPerServingRecipe = !batchBased && recipeBased;
        boolean hasRecipeIngredients = recipeIngredients != null && !recipeIngredients.isEmpty();
        if (usesPerServingRecipe != hasRecipeIngredients) {
            throw new BusinessException("Select ingredients and enter quantities per serving");
        }
        if (usesPerServingRecipe) {
            validatePerServingIngredients(product.getBusinessId(), recipeIngredients);
        }

        boolean changesFromProductStock =
                product.getId() != null
                        && "PRODUCT_STOCK".equals(previousPolicy)
                        && !"PRODUCT_STOCK".equals(policy);
        if (changesFromProductStock
                && jdbc.queryForObject(
                                "SELECT count(*) FROM dukan_khata.inventory_items WHERE business_id=? AND product_id=? AND current_quantity<>0",
                                Long.class,
                                product.getBusinessId(),
                                product.getId())
                        > 0) {
            throw new BusinessException(
                    "Reconcile remaining finished stock before changing inventory policy");
        }

        product.setInventoryPolicy(policy);
        product.setEstimatedUnitCost(estimatedUnitCost);
        product.getCupIngredients().clear();
        if (usesPerServingRecipe) {
            product.getCupIngredients().putAll(recipeIngredients);
        }
    }

    private void validatePerServingIngredients(Long businessId, Map<Long, BigDecimal> ingredients) {
        for (var ingredient : ingredients.entrySet()) {
            List<String> units =
                    jdbc.queryForList(
                            "SELECT base_unit FROM dukan_khata.ingredients WHERE business_id=? AND id=? AND active AND inventory_tracking_enabled",
                            String.class,
                            businessId,
                            ingredient.getKey());
            if (units.isEmpty()
                    || ("PIECE".equals(units.getFirst())
                            && ingredient.getValue().stripTrailingZeros().scale() > 0)) {
                throw new BusinessException(
                        "Use active stock-tracked ingredients and whole pieces");
            }
        }
    }

    // Create a new product
    @Override
    @Transactional
    public ProductResponse createProduct(Long businessId, CreateProductRequest request) {

        requireActiveOwnedBusiness(businessId);

        String normalizedName = request.name().strip();

        if (productRepository.existsByBusinessIdAndNormalizedName(businessId, normalizedName)) {

            throw new DuplicateResourceException("Product name already exists in this business");
        }

        Product product = productMapper.toEntity(request, businessId);

        configureInventoryPolicy(
                product,
                request.inventoryPolicy(),
                request.estimatedUnitCost(),
                request.cupIngredients());
        Product savedProduct = productRepository.saveAndFlush(product);

        // Invalidate the old product list
        productCacheService.evictProductList(businessId);

        log.debug(
                "Product persisted: businessId={}, productId={}", businessId, savedProduct.getId());

        return productMapper.toResponse(savedProduct);
    }

    // Retrieve products with optional filters
    @Override
    public List<ProductResponse> getAllProducts(
            Long businessId, ProductTrackingType trackingType, Boolean active) {

        // Always validate ownership before cache access
        businessService.requireOwnedBusiness(businessId);

        List<ProductResponse> products = productCacheService.getProducts(businessId);

        // Apply filters to the cached product list
        return products.stream()
                .filter(product -> trackingType == null || product.trackingType() == trackingType)
                .filter(product -> active == null || product.active() == active)
                .toList();
    }

    // Retrieve a specific product
    @Override
    public ProductResponse getProductById(Long businessId, Long productId) {

        // Validate business ownership before cache access
        businessService.requireOwnedBusiness(businessId);

        return productCacheService.getProductDetails(businessId, productId);
    }

    // Update an existing product
    @Override
    @Transactional
    public ProductResponse updateProduct(
            Long businessId, Long productId, UpdateProductRequest request) {

        requireActiveOwnedBusiness(businessId);
        // Serialize policy changes with sales and stock receipts.
        jdbc.queryForObject(
                "SELECT id FROM dukan_khata.businesses WHERE id=? FOR UPDATE",
                Long.class,
                businessId);

        Product product = requireProduct(businessId, productId);

        if (!product.isActive()) {

            throw new BusinessException("Restore the archived product before updating it");
        }

        String normalizedName = request.name().strip();

        if (productRepository.existsByBusinessIdAndNormalizedNameExcludingProduct(
                businessId, normalizedName, productId)) {

            throw new DuplicateResourceException("Product name already exists in this business");
        }

        boolean recipeMetadataChanged =
                !product.getName().equals(normalizedName)
                        || !product.getSellingUnit().equals(request.sellingUnit().strip())
                        || product.getSellingPrice().compareTo(request.sellingPrice()) != 0;
        productMapper.updateEntity(product, request);

        configureInventoryPolicy(
                product,
                request.inventoryPolicy(),
                request.estimatedUnitCost(),
                request.cupIngredients());
        Product updatedProduct = productRepository.saveAndFlush(product);

        // Invalidate list and individual product details
        // Inventory details and filtered pages depend on this name and active flag.
        inventoryCacheService.evictInventoryCaches(businessId);
        productCacheService.evictProductCaches(businessId, productId);

        if (recipeMetadataChanged) {
            recipeCacheService.evictProductRecipes(businessId, productId);
            productRecipeRepository
                    .findIdsByBusinessAndProduct(businessId, productId)
                    .forEach(
                            recipeId ->
                                    recipeCacheService.evictRecipeDetails(
                                            businessId, productId, recipeId));
        }

        log.debug("Product update flushed: businessId={}, productId={}", businessId, productId);

        return productMapper.toResponse(updatedProduct);
    }

    // Archive a product
    @Override
    @Transactional
    public ProductResponse archiveProduct(Long businessId, Long productId) {

        requireActiveOwnedBusiness(businessId);

        Product product = requireProduct(businessId, productId);

        if (!product.isActive()) {

            return productMapper.toResponse(product);
        }

        product.setActive(false);

        Product archivedProduct = productRepository.saveAndFlush(product);

        // Remove outdated product caches
        // Inventory details and filtered pages depend on this name and active flag.
        inventoryCacheService.evictInventoryCaches(businessId);
        productCacheService.evictProductCaches(businessId, productId);

        log.debug("Product archive flushed: businessId={}, productId={}", businessId, productId);

        return productMapper.toResponse(archivedProduct);
    }

    // Restore an archived product
    @Override
    @Transactional
    public ProductResponse restoreProduct(Long businessId, Long productId) {

        requireActiveOwnedBusiness(businessId);

        Product product = requireProduct(businessId, productId);

        if (product.isActive()) {

            return productMapper.toResponse(product);
        }

        product.setActive(true);

        Product restoredProduct = productRepository.saveAndFlush(product);

        // Remove outdated product caches
        // Inventory details and filtered pages depend on this name and active flag.
        inventoryCacheService.evictInventoryCaches(businessId);
        productCacheService.evictProductCaches(businessId, productId);

        log.debug("Product restore flushed: businessId={}, productId={}", businessId, productId);

        return productMapper.toResponse(restoredProduct);
    }

    // Find the product inside the specified business
    private Product requireProduct(Long businessId, Long productId) {

        return productRepository
                .findByIdAndBusinessId(productId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
    }

    // Validate business ownership and active status
    private void requireActiveOwnedBusiness(Long businessId) {

        Business business = businessService.requireOwnedBusiness(businessId);

        if (!business.isActive()) {

            throw new BusinessException("Business is not active");
        }
    }
}
