package com.dukanKhataBackend.demo.modules.ingredient.repository;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface IngredientRepository
        extends JpaRepository<Ingredient, Long> {

    // Get all ingredients belonging to a business

    List<Ingredient> findAllByBusinessIdOrderByNameAsc(
            Long businessId
    );

    // Get ingredients based on active status

    List<Ingredient> findAllByBusinessIdAndActiveOrderByNameAsc(
            Long businessId,
            boolean active
    );

    // Get ingredients based on base unit

    List<Ingredient> findAllByBusinessIdAndBaseUnitOrderByNameAsc(
            Long businessId,
            BaseUnit baseUnit
    );

    // Get ingredients based on base unit and active status

    List<Ingredient> findAllByBusinessIdAndBaseUnitAndActiveOrderByNameAsc(
            Long businessId,
            BaseUnit baseUnit,
            boolean active
    );

    // Find a specific ingredient belonging to a business

    Optional<Ingredient> findByIdAndBusinessId(
            Long id,
            Long businessId
    );

    // Find a specific active ingredient

    Optional<Ingredient> findByIdAndBusinessIdAndActiveTrue(
            Long id,
            Long businessId
    );

    // Fetch multiple ingredients in a single database query

    List<Ingredient> findAllByBusinessIdAndIdIn(
            Long businessId,
            Collection<Long> ids
    );

    // Check duplicate ingredient name during creation

    @Query("""
            SELECT CASE WHEN COUNT(i) > 0
            THEN true ELSE false END
            FROM Ingredient i
            WHERE i.businessId = :businessId
            AND LOWER(TRIM(i.name)) = LOWER(TRIM(:name))
            """)
    boolean existsByBusinessIdAndNormalizedName(
            @Param("businessId") Long businessId,
            @Param("name") String name
    );

    // Check duplicate ingredient name during update
    // Exclude the ingredient currently being updated

    @Query("""
            SELECT CASE WHEN COUNT(i) > 0
            THEN true ELSE false END
            FROM Ingredient i
            WHERE i.businessId = :businessId
            AND i.id <> :ingredientId
            AND LOWER(TRIM(i.name)) = LOWER(TRIM(:name))
            """)
    boolean existsByBusinessIdAndNormalizedNameExcludingIngredient(
            @Param("businessId") Long businessId,
            @Param("name") String name,
            @Param("ingredientId") Long ingredientId
    );

}
