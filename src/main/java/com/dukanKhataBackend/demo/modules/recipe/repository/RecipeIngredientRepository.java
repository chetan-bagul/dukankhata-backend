package com.dukanKhataBackend.demo.modules.recipe.repository;

import com.dukanKhataBackend.demo.modules.recipe.entity.RecipeIngredient;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface RecipeIngredientRepository
        extends JpaRepository<RecipeIngredient, Long> {

    // Get all ingredients required for a recipe

    List<RecipeIngredient> findAllByBusinessIdAndRecipeIdOrderByIdAsc(
            Long businessId,
            Long recipeId
    );

    // Fetch ingredients for multiple recipes

    List<RecipeIngredient> findAllByBusinessIdAndRecipeIdInOrderByRecipeIdAscIdAsc(
            Long businessId,
            Collection<Long> recipeIds
    );

    // Get a particular recipe ingredient

    Optional<RecipeIngredient> findByIdAndBusinessIdAndRecipeId(
            Long recipeIngredientId,
            Long businessId,
            Long recipeId
    );

    // Check whether an ingredient is already in a recipe

    boolean existsByBusinessIdAndRecipeIdAndIngredientId(
            Long businessId,
            Long recipeId,
            Long ingredientId
    );

    // Count ingredients in a recipe

    long countByBusinessIdAndRecipeId(
            Long businessId,
            Long recipeId
    );

    // Check whether an ingredient has recipe history

    boolean existsByBusinessIdAndIngredientId(
            Long businessId,
            Long ingredientId
    );

    // Check whether a package has recipe history

    boolean existsByBusinessIdAndPackageId(
            Long businessId,
            Long packageId
    );

    // Check whether an ingredient is used in an active recipe

    @Query("""
            SELECT CASE WHEN COUNT(ri) > 0
                        THEN TRUE ELSE FALSE END
            FROM RecipeIngredient ri, ProductRecipe r
            WHERE ri.recipeId = r.id
              AND ri.businessId = r.businessId
              AND ri.businessId = :businessId
              AND ri.ingredientId = :ingredientId
              AND r.active = TRUE
            """)
    boolean isIngredientUsedInActiveRecipe(
            @Param("businessId") Long businessId,
            @Param("ingredientId") Long ingredientId
    );

    // Check whether a package is used in an active recipe

    @Query("""
            SELECT CASE WHEN COUNT(ri) > 0
                        THEN TRUE ELSE FALSE END
            FROM RecipeIngredient ri, ProductRecipe r
            WHERE ri.recipeId = r.id
              AND ri.businessId = r.businessId
              AND ri.businessId = :businessId
              AND ri.packageId = :packageId
              AND r.active = TRUE
            """)
    boolean isPackageUsedInActiveRecipe(
            @Param("businessId") Long businessId,
            @Param("packageId") Long packageId
    );
}
