package com.dukanKhataBackend.demo.modules.product.repository;

import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductRepository
        extends JpaRepository<Product, Long> {

    // Get all products belonging to a business
    List<Product> findAllByBusinessIdOrderByNameAsc(
            Long businessId
    );

    // Get active or archived products
    List<Product> findAllByBusinessIdAndActiveOrderByNameAsc(
            Long businessId,
            boolean active
    );

    // Get products by tracking type and active status
    List<Product> findAllByBusinessIdAndTrackingTypeAndActiveOrderByNameAsc(
            Long businessId,
            ProductTrackingType trackingType,
            boolean active
    );

    // Find a specific product within a business
    Optional<Product> findByIdAndBusinessId(
            Long id,
            Long businessId
    );

    // Check duplicate product name during creation
    @Query("""
            SELECT CASE WHEN COUNT(p) > 0
                        THEN TRUE ELSE FALSE END
            FROM Product p
            WHERE p.businessId = :businessId
            AND LOWER(TRIM(p.name)) = LOWER(TRIM(:name))
            """)
    boolean existsByBusinessIdAndNormalizedName(
            @Param("businessId") Long businessId,
            @Param("name") String name
    );

    // Check duplicate product name during update
    @Query("""
            SELECT CASE WHEN COUNT(p) > 0
                        THEN TRUE ELSE FALSE END
            FROM Product p
            WHERE p.businessId = :businessId
            AND LOWER(TRIM(p.name)) = LOWER(TRIM(:name))
            AND p.id <> :productId
            """)
    boolean existsByBusinessIdAndNormalizedNameExcludingProduct(
            @Param("businessId") Long businessId,
            @Param("name") String name,
            @Param("productId") Long productId
    );

    // Lock a product before creating or updating its recipe

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT p
        FROM Product p
        WHERE p.id = :productId
          AND p.businessId = :businessId
        """)
    Optional<Product> findByIdAndBusinessIdForUpdate(
            @Param("productId") Long productId,
            @Param("businessId") Long businessId
    );

}
