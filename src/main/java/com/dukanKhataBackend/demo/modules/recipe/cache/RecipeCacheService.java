package com.dukanKhataBackend.demo.modules.recipe.cache;

import com.dukanKhataBackend.demo.common.cache.CacheNames;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;
import com.dukanKhataBackend.demo.modules.recipe.entity.ProductRecipe;
import com.dukanKhataBackend.demo.modules.recipe.entity.RecipeIngredient;
import com.dukanKhataBackend.demo.modules.recipe.enums.RecipeOutputMode;
import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeMapper;
import com.dukanKhataBackend.demo.modules.recipe.repository.ProductRecipeRepository;
import com.dukanKhataBackend.demo.modules.recipe.repository.RecipeIngredientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class RecipeCacheService {
    private static final String PRODUCT_KEY = "'business:' + #p0 + ':product:' + #p1";
    private static final String RECIPE_KEY = PRODUCT_KEY + " + ':recipe:' + #p2";

    private final ProductRecipeRepository recipeRepository;
    private final RecipeIngredientRepository recipeIngredientRepository;
    private final RecipeMapper recipeMapper;

    @Cacheable(cacheNames = CacheNames.ACTIVE_RECIPES, key = PRODUCT_KEY)
    public RecipeResponse getActiveRecipe(Long businessId, Long productId, Product product) {
        ProductRecipe recipe = recipeRepository.findByBusinessIdAndProductIdAndActiveTrue(businessId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Active recipe not found"));
        return buildRecipeResponse(product, recipe);
    }

    @Cacheable(cacheNames = CacheNames.RECIPE_DETAILS, key = RECIPE_KEY)
    public RecipeResponse getRecipeById(Long businessId, Long productId, Long recipeId, Product product) {
        ProductRecipe recipe = recipeRepository.findByIdAndBusinessIdAndProductId(recipeId, businessId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Recipe not found"));
        return buildRecipeResponse(product, recipe);
    }

    @Cacheable(cacheNames = CacheNames.RECIPE_HISTORY, key = PRODUCT_KEY)
    public List<RecipeResponse> getRecipeHistory(Long businessId, Long productId, Product product) {
        List<ProductRecipe> recipes =
                recipeRepository
                        .findAllByBusinessIdAndProductIdOrderByVersionDesc(
                                businessId,
                                productId
                        );

        if (recipes.isEmpty()) {

            return List.of();
        }

        // Collect recipe IDs

        List<Long> recipeIds =
                recipes.stream()
                        .map(ProductRecipe::getId)
                        .toList();

        // Fetch ingredients of all recipes in one query
        // Avoid N+1 database queries

        List<RecipeIngredient> allIngredients =
                recipeIngredientRepository
                        .findAllByBusinessIdAndRecipeIdInOrderByRecipeIdAscIdAsc(
                                businessId,
                                recipeIds
                        );

        // Group ingredients by recipe ID

        Map<Long, List<RecipeIngredient>> ingredientsByRecipeId =
                new HashMap<>();

        for (RecipeIngredient ingredient : allIngredients) {

            ingredientsByRecipeId
                    .computeIfAbsent(
                            ingredient.getRecipeId(),
                            key -> new ArrayList<>()
                    )
                    .add(ingredient);
        }

        // Prepare response for every recipe version

        List<RecipeResponse> responses =
                new ArrayList<>();

        for (ProductRecipe recipe : recipes) {

            List<RecipeIngredient> ingredients =
                    ingredientsByRecipeId.getOrDefault(
                            recipe.getId(),
                            List.of()
                    );

            RecipeResponse response =
                    buildRecipeResponse(
                            product,
                            recipe,
                            ingredients
                    );

            responses.add(response);
        }

        return responses;
    }

    @CacheEvict(cacheNames = {CacheNames.ACTIVE_RECIPES, CacheNames.RECIPE_HISTORY}, key = PRODUCT_KEY)
    public void evictProductRecipes(Long businessId, Long productId) {
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = {CacheNames.ACTIVE_RECIPES, CacheNames.RECIPE_HISTORY}, key = PRODUCT_KEY),
            @CacheEvict(cacheNames = CacheNames.RECIPE_DETAILS, key = RECIPE_KEY)
    })
    public void evictRecipeVersion(Long businessId, Long productId, Long recipeId) {
    }

    @CacheEvict(cacheNames = CacheNames.RECIPE_DETAILS, key = RECIPE_KEY)
    public void evictRecipeDetails(Long businessId, Long productId, Long recipeId) {
    }

    // Build recipe response

    public RecipeResponse buildRecipeResponse(
            Product product,
            ProductRecipe recipe
    ) {

        List<RecipeIngredient> ingredients =
                recipeIngredientRepository
                        .findAllByBusinessIdAndRecipeIdOrderByIdAsc(
                                recipe.getBusinessId(),
                                recipe.getId()
                        );

        return buildRecipeResponse(
                product,
                recipe,
                ingredients
        );
    }

    private RecipeResponse buildRecipeResponse(
            Product product,
            ProductRecipe recipe,
            List<RecipeIngredient> ingredients
    ) {

        BigDecimal remainingVolumeMl = null;

        // Calculate remaining volume using stored recipe values

        if (recipe.getOutputMode()
                == RecipeOutputMode.VOLUME_BASED) {

            BigDecimal consumedVolume =
                    recipe.getServingSizeMl()
                            .multiply(
                                    BigDecimal.valueOf(
                                            recipe.getServingsPerBatch()
                                    )
                            );

            remainingVolumeMl =
                    recipe.getUsableOutputVolumeMl()
                            .subtract(consumedVolume)
                            .setScale(
                                    3,
                                    RoundingMode.UNNECESSARY
                            );
        }

        // Estimated revenue uses current product selling price
        // This is not historical sales revenue

        BigDecimal estimatedRevenue =
                product.getSellingPrice()
                        .multiply(
                                BigDecimal.valueOf(
                                        recipe.getServingsPerBatch()
                                )
                        )
                        .setScale(
                                2,
                                RoundingMode.HALF_UP
                        );

        return recipeMapper.toResponse(
                recipe,
                product,
                ingredients,
                remainingVolumeMl,
                estimatedRevenue
        );
    }

}
