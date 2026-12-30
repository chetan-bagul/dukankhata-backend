package com.dukanKhataBackend.demo.modules.recipe.repository;

import com.dukanKhataBackend.demo.modules.recipe.entity.ProductRecipe;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProductRecipeRepository
        extends JpaRepository<ProductRecipe, Long> {

    // Get all recipe versions belonging to a business

    List<ProductRecipe>
    findAllByBusinessIdOrderByProductIdAscVersionDesc(
            Long businessId
    );

    // Get all active recipes belonging to a business

    List<ProductRecipe>
    findAllByBusinessIdAndActiveTrueOrderByProductIdAsc(
            Long businessId
    );

    // Get the currently active recipe of a product

    Optional<ProductRecipe>
    findByBusinessIdAndProductIdAndActiveTrue(
            Long businessId,
            Long productId
    );

    // Get complete recipe version history of a product

    List<ProductRecipe>
    findAllByBusinessIdAndProductIdOrderByVersionDesc(
            Long businessId,
            Long productId
    );

    @Query("select recipe.id from ProductRecipe recipe where recipe.businessId = :businessId and recipe.productId = :productId")
    List<Long> findIdsByBusinessAndProduct(@Param("businessId") Long businessId, @Param("productId") Long productId);

    // Find a recipe using recipe ID, business ID and product ID

    Optional<ProductRecipe>
    findByIdAndBusinessIdAndProductId(
            Long recipeId,
            Long businessId,
            Long productId
    );

    // Find a specific recipe version

    Optional<ProductRecipe>
    findByBusinessIdAndProductIdAndVersion(
            Long businessId,
            Long productId,
            Integer version
    );

    // Check whether a product already has an active recipe

    boolean existsByBusinessIdAndProductIdAndActiveTrue(
            Long businessId,
            Long productId
    );

    // Fetch active recipes for multiple products

    List<ProductRecipe>
    findAllByBusinessIdAndProductIdInAndActiveTrue(
            Long businessId,
            Collection<Long> productIds
    );

    // Find the latest recipe version number
    // Return zero when no previous recipe exists

    @Query("""
            SELECT COALESCE(MAX(r.version), 0)
            FROM ProductRecipe r
            WHERE r.businessId = :businessId
            AND r.productId = :productId
            """)
    Integer findLatestVersion(
            @Param("businessId") Long businessId,
            @Param("productId") Long productId
    );

}
