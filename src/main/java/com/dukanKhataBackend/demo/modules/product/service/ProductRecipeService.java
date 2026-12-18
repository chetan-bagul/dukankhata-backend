package com.dukanKhataBackend.demo.modules.product.service;

import com.dukanKhataBackend.demo.modules.product.dto.request.CreateProductWithRecipeRequest;
import com.dukanKhataBackend.demo.modules.product.dto.response.ProductWithRecipeResponse;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.UpdateRecipeConfigurationRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.UpdateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipeResponse;
import com.dukanKhataBackend.demo.modules.recipe.security.RecipeBusinessAccess;
import com.dukanKhataBackend.demo.modules.recipe.service.RecipeConfigurationResolver;
import com.dukanKhataBackend.demo.modules.recipe.service.RecipeService;
import com.dukanKhataBackend.demo.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductRecipeService {
    private final ProductService productService;
    private final RecipeService recipeService;
    private final RecipeConfigurationResolver resolver;
    private final RecipeBusinessAccess businessAccess;

    @Transactional
    public ProductWithRecipeResponse create(Long businessId, CreateProductWithRecipeRequest request) {
        businessAccess.lockActiveBusiness(businessId);
        if (request.product().trackingType() != ProductTrackingType.BATCH_BASED) {
            throw new BusinessException("Recipe configuration requires a batch-based product");
        }
        var configuration = resolver.resolve(businessId, request.recipe());
        var product = productService.createProduct(businessId, request.product());
        var recipe = recipeService.createRecipe(businessId, product.id(), configuration);
        return new ProductWithRecipeResponse(product, recipe);
    }

    @Transactional
    public RecipeResponse update(Long businessId, Long productId, UpdateRecipeConfigurationRequest request) {
        businessAccess.lockActiveBusiness(businessId);
        var configuration = resolver.resolve(businessId, request.recipe());
        return recipeService.updateRecipe(businessId, productId,
                new UpdateRecipeRequest(request.expectedVersion(), configuration));
    }
}
