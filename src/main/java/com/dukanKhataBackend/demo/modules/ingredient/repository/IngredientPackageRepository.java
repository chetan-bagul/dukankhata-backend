package com.dukanKhataBackend.demo.modules.ingredient.repository;

import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface IngredientPackageRepository
        extends JpaRepository<IngredientPackage, Long> {

    // Get all packages belonging to a business

    List<IngredientPackage> findAllByBusinessIdOrderByPackageNameAsc(
            Long businessId
    );

    // Get all packages of a specific ingredient

    List<IngredientPackage>
    findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
            Long businessId,
            Long ingredientId
    );

    // Get active or archived packages

    List<IngredientPackage>
    findAllByBusinessIdAndIngredientIdAndActiveOrderByPackageNameAsc(
            Long businessId,
            Long ingredientId,
            boolean active
    );

    // Find package belonging to a business

    Optional<IngredientPackage> findByIdAndBusinessId(
            Long id,
            Long businessId
    );

    // Find package belonging to business and ingredient

    Optional<IngredientPackage>
    findByIdAndBusinessIdAndIngredientId(
            Long id,
            Long businessId,
            Long ingredientId
    );

    // Find specific active package

    Optional<IngredientPackage>
    findByIdAndBusinessIdAndIngredientIdAndActiveTrue(
            Long id,
            Long businessId,
            Long ingredientId
    );

    // Fetch multiple packages in one database query

    List<IngredientPackage> findAllByBusinessIdAndIdIn(
            Long businessId,
            Collection<Long> ids
    );

    // Check whether ingredient has any packages

    boolean existsByBusinessIdAndIngredientId(
            Long businessId,
            Long ingredientId
    );

    // Check whether ingredient has active packages

    boolean existsByBusinessIdAndIngredientIdAndActiveTrue(
            Long businessId,
            Long ingredientId
    );

    // Check duplicate package name during creation

    @Query("""
            SELECT CASE WHEN COUNT(p) > 0
            THEN true ELSE false END
            FROM IngredientPackage p
            WHERE p.businessId = :businessId
            AND p.ingredientId = :ingredientId
            AND LOWER(TRIM(p.packageName)) =
                LOWER(TRIM(:packageName))
            """)
    boolean existsByNormalizedPackageName(
            @Param("businessId") Long businessId,
            @Param("ingredientId") Long ingredientId,
            @Param("packageName") String packageName
    );

    // Check duplicate package name during update

    @Query("""
            SELECT CASE WHEN COUNT(p) > 0
            THEN true ELSE false END
            FROM IngredientPackage p
            WHERE p.businessId = :businessId
            AND p.ingredientId = :ingredientId
            AND p.id <> :packageId
            AND LOWER(TRIM(p.packageName)) =
                LOWER(TRIM(:packageName))
            """)
    boolean existsByNormalizedPackageNameExcludingPackage(
            @Param("businessId") Long businessId,
            @Param("ingredientId") Long ingredientId,
            @Param("packageName") String packageName,
            @Param("packageId") Long packageId
    );

    // Compatibility method for package creation

    default boolean
    existsByBusinessIdAndIngredientIdAndNormalizedPackageName(
            Long businessId,
            Long ingredientId,
            String packageName
    ) {

        return existsByNormalizedPackageName(
                businessId,
                ingredientId,
                packageName
        );
    }

    // Compatibility method for package update

    default boolean
    existsByBusinessIdAndIngredientIdAndNormalizedPackageNameExcludingPackage(
            Long businessId,
            Long ingredientId,
            String packageName,
            Long packageId
    ) {

        return existsByNormalizedPackageNameExcludingPackage(
                businessId,
                ingredientId,
                packageName,
                packageId
        );
    }
}
