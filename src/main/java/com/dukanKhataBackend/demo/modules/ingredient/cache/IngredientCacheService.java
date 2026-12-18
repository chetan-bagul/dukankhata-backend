package com.dukanKhataBackend.demo.modules.ingredient.cache;

import com.dukanKhataBackend.demo.common.cache.CacheNames;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientResponse;
import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.mapper.IngredientMapper;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;

import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class IngredientCacheService {

    private final IngredientRepository ingredientRepository;
    private final IngredientMapper ingredientMapper;


    // =====================================================
    // 1. CACHE ALL INGREDIENTS FOR A BUSINESS
    // =====================================================

    @Cacheable(
            cacheNames = CacheNames.INGREDIENTS,
            key = "'business:' + #p0"
    )
    public List<IngredientResponse> getAllIngredients(
            Long businessId
    ) {

        log.debug(
                "Ingredient list cache miss for business: {}",
                businessId
        );

        List<Ingredient> ingredients =
                ingredientRepository
                        .findAllByBusinessIdOrderByNameAsc(
                                businessId
                        );

        return ingredients.stream()
                .map(ingredientMapper::toResponse)
                .toList();
    }


    // =====================================================
    // 2. CACHE INGREDIENT DETAILS
    // =====================================================

    @Cacheable(
            cacheNames = CacheNames.INGREDIENT_DETAILS,
            key = "'business:' + #p0 + ':ingredient:' + #p1"
    )
    public IngredientResponse getIngredientById(
            Long businessId,
            Long ingredientId
    ) {

        log.debug(
                "Ingredient details cache miss. " +
                        "Business: {}, Ingredient: {}",
                businessId,
                ingredientId
        );

        Ingredient ingredient =
                ingredientRepository
                        .findByIdAndBusinessId(
                                ingredientId,
                                businessId
                        )
                        .orElseThrow(
                                () -> new ResourceNotFoundException(
                                        "Ingredient not found"
                                )
                        );

        return ingredientMapper.toResponse(ingredient);
    }


    // =====================================================
    // 3. EVICT INGREDIENT LIST CACHE
    // =====================================================

    @CacheEvict(
            cacheNames = CacheNames.INGREDIENTS,
            key = "'business:' + #p0"
    )
    public void evictIngredientList(Long businessId) {

        log.debug(
                "Ingredient list eviction requested. Business: {}",
                businessId
        );
    }


    // =====================================================
    // 4. EVICT INGREDIENT LIST AND DETAILS
    // =====================================================

    @Caching(evict = {

            @CacheEvict(
                    cacheNames = CacheNames.INGREDIENTS,
                    key = "'business:' + #p0"
            ),

            @CacheEvict(
                    cacheNames = CacheNames.INGREDIENT_DETAILS,
                    key = "'business:' + #p0 + ':ingredient:' + #p1"
            )

    })
    public void evictIngredientCaches(
            Long businessId,
            Long ingredientId
    ) {

        log.debug(
                "Ingredient cache eviction requested. " +
                        "Business: {}, Ingredient: {}",
                businessId,
                ingredientId
        );
    }


    // =====================================================
    // 5. EVICT PACKAGE LIST AND PACKAGE DETAILS
    // =====================================================
    @Caching(evict = {

            @CacheEvict(
                    cacheNames = CacheNames.INGREDIENT_PACKAGES,
                    key = "'business:' + #p0 + ':ingredient:' + #p1"
            ),

            @CacheEvict(
                    cacheNames = CacheNames.INGREDIENT_PACKAGE_DETAILS,
                    key = "'business:' + #p0 + ':ingredient:' + #p1 + ':package:' + #p2"
            )

    })
    public void evictArchivedPackageCaches(
            Long businessId,
            Long ingredientId,
            Long packageId
    ) {

        log.debug(
                "Package cache eviction requested. Business: {}, Ingredient: {}, Package: {}",
                businessId,
                ingredientId,
                packageId
        );
    }
}