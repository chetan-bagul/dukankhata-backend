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


    // =====================================================
    // 1. GET ALL PACKAGES BELONGING TO A BUSINESS
    // =====================================================

    List<IngredientPackage> findAllByBusinessIdOrderByPackageNameAsc(
            Long businessId
    );


    // =====================================================
    // 2. GET ALL PACKAGES OF A SPECIFIC INGREDIENT
    // =====================================================

    List<IngredientPackage>
    findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
            Long businessId,
            Long ingredientId
    );


    // =====================================================
    // 3. GET ACTIVE OR ARCHIVED PACKAGES
    // =====================================================

    List<IngredientPackage>
    findAllByBusinessIdAndIngredientIdAndActiveOrderByPackageNameAsc(
            Long businessId,
            Long ingredientId,
            boolean active
    );


    // =====================================================
    // 4. FIND PACKAGE BELONGING TO A BUSINESS
    // =====================================================

    Optional<IngredientPackage> findByIdAndBusinessId(
            Long id,
            Long businessId
    );


    // =====================================================
    // 5. FIND PACKAGE BELONGING TO BUSINESS AND INGREDIENT
    // =====================================================

    Optional<IngredientPackage>
    findByIdAndBusinessIdAndIngredientId(
            Long id,
            Long businessId,
            Long ingredientId
    );


    // =====================================================
    // 6. FIND SPECIFIC ACTIVE PACKAGE
    // =====================================================

    Optional<IngredientPackage>
    findByIdAndBusinessIdAndIngredientIdAndActiveTrue(
            Long id,
            Long businessId,
            Long ingredientId
    );


    // =====================================================
    // 7. FETCH MULTIPLE PACKAGES IN ONE DATABASE QUERY
    // =====================================================

    List<IngredientPackage> findAllByBusinessIdAndIdIn(
            Long businessId,
            Collection<Long> ids
    );


    // =====================================================
    // 8. CHECK WHETHER INGREDIENT HAS ANY PACKAGES
    // =====================================================

    boolean existsByBusinessIdAndIngredientId(
            Long businessId,
            Long ingredientId
    );


    // =====================================================
    // 9. CHECK WHETHER INGREDIENT HAS ACTIVE PACKAGES
    // =====================================================

    boolean existsByBusinessIdAndIngredientIdAndActiveTrue(
            Long businessId,
            Long ingredientId
    );


    // =====================================================
    // 10. CHECK DUPLICATE PACKAGE NAME DURING CREATION
    // =====================================================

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


    // =====================================================
    // 11. CHECK DUPLICATE PACKAGE NAME DURING UPDATE
    // =====================================================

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


    // =====================================================
    // 12. COMPATIBILITY METHOD FOR PACKAGE CREATION
    // =====================================================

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


    // =====================================================
    // 13. COMPATIBILITY METHOD FOR PACKAGE UPDATE
    // =====================================================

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