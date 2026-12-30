package com.dukanKhataBackend.demo.modules.inventory.repository;

import com.dukanKhataBackend.demo.modules.inventory.entity.StockMovement;
import com.dukanKhataBackend.demo.modules.inventory.enums.StockMovementType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.repository.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

public interface StockMovementRepository
        extends Repository<StockMovement, Long> {

    // Save new stock movement

    <S extends StockMovement> S save(S movement);

    // Business-specific movement lookup

    Optional<StockMovement> findByIdAndBusinessId(
            Long id,
            Long businessId
    );

    // Complete business movement history

    Page<StockMovement> findAllByBusinessIdOrderByCreatedAtDescIdDesc(
            Long businessId,
            Pageable pageable
    );

    // Movement history of an inventory item

    Page<StockMovement> findAllByBusinessIdAndInventoryItemIdOrderByCreatedAtDescIdDesc(
            Long businessId,
            Long inventoryItemId,
            Pageable pageable
    );

    // Filter business movements by type

    Page<StockMovement> findAllByBusinessIdAndMovementTypeOrderByCreatedAtDescIdDesc(
            Long businessId,
            StockMovementType movementType,
            Pageable pageable
    );

    // Filter item movements by type

    Page<StockMovement> findAllByBusinessIdAndInventoryItemIdAndMovementTypeOrderByCreatedAtDescIdDesc(
            Long businessId,
            Long inventoryItemId,
            StockMovementType movementType,
            Pageable pageable
    );

    // Check whether opening stock exists

    boolean existsByBusinessIdAndInventoryItemIdAndMovementType(
            Long businessId,
            Long inventoryItemId,
            StockMovementType movementType
    );

    // Prevent duplicate source movements

    boolean existsByBusinessIdAndInventoryItemIdAndMovementTypeAndReferenceTypeAndReferenceId(
            Long businessId,
            Long inventoryItemId,
            StockMovementType movementType,
            String referenceType,
            Long referenceId
    );

    // Retrieve movement by source reference

    Optional<StockMovement> findByBusinessIdAndInventoryItemIdAndMovementTypeAndReferenceTypeAndReferenceId(
            Long businessId,
            Long inventoryItemId,
            StockMovementType movementType,
            String referenceType,
            Long referenceId
    );

    // Latest recorded stock movement

    Optional<StockMovement> findFirstByBusinessIdAndInventoryItemIdOrderByCreatedAtDescIdDesc(
            Long businessId,
            Long inventoryItemId
    );

    // Business movement count

    long countByBusinessId(
            Long businessId
    );

    // Inventory item movement count

    long countByBusinessIdAndInventoryItemId(
            Long businessId,
            Long inventoryItemId
    );

    // Business movement history by date
    //
    // Start date is inclusive.
    // End date is exclusive.

    @Query("""
            SELECT m
            FROM StockMovement m
            WHERE m.businessId = :businessId
            AND m.createdAt >= :startDate
            AND m.createdAt < :endDate
            ORDER BY m.createdAt DESC, m.id DESC
            """)
    Page<StockMovement> findMovementsByDateRange(
            @Param("businessId") Long businessId,
            @Param("startDate") Instant startDate,
            @Param("endDate") Instant endDate,
            Pageable pageable
    );

    // Inventory item history by date

    @Query("""
            SELECT m
            FROM StockMovement m
            WHERE m.businessId = :businessId
            AND m.inventoryItemId = :inventoryItemId
            AND m.createdAt >= :startDate
            AND m.createdAt < :endDate
            ORDER BY m.createdAt DESC, m.id DESC
            """)
    Page<StockMovement> findItemMovementsByDateRange(
            @Param("businessId") Long businessId,
            @Param("inventoryItemId") Long inventoryItemId,
            @Param("startDate") Instant startDate,
            @Param("endDate") Instant endDate,
            Pageable pageable
    );

    // Flexible movement history filters
    //
    // Null filter values mean no restriction
    // for that particular field.

    @Query("""
            SELECT m
            FROM StockMovement m
            WHERE m.businessId = :businessId

            AND (
                :inventoryItemId IS NULL
                OR m.inventoryItemId = :inventoryItemId
            )

            AND (
                :movementType IS NULL
                OR m.movementType = :movementType
            )

            AND m.createdAt >= :startDate
            AND m.createdAt < :endDate

            ORDER BY m.createdAt DESC, m.id DESC
            """)
    Page<StockMovement> findFilteredMovements(
            @Param("businessId") Long businessId,
            @Param("inventoryItemId") Long inventoryItemId,
            @Param("movementType") StockMovementType movementType,
            @Param("startDate") Instant startDate,
            @Param("endDate") Instant endDate,
            Pageable pageable
    );

    // Calculate total stock received

    @Query("""
            SELECT COALESCE(SUM(m.quantity), 0)
            FROM StockMovement m
            WHERE m.businessId = :businessId
            AND m.inventoryItemId = :inventoryItemId
            AND m.quantity > 0
            AND m.createdAt >= :startDate
            AND m.createdAt < :endDate
            """)
    BigDecimal calculateTotalStockIn(
            @Param("businessId") Long businessId,
            @Param("inventoryItemId") Long inventoryItemId,
            @Param("startDate") Instant startDate,
            @Param("endDate") Instant endDate
    );

    // Calculate total stock consumed
    //
    // Return a positive quantity for reporting.

    @Query("""
            SELECT COALESCE(SUM(-m.quantity), 0)
            FROM StockMovement m
            WHERE m.businessId = :businessId
            AND m.inventoryItemId = :inventoryItemId
            AND m.quantity < 0
            AND m.createdAt >= :startDate
            AND m.createdAt < :endDate
            """)
    BigDecimal calculateTotalStockOut(
            @Param("businessId") Long businessId,
            @Param("inventoryItemId") Long inventoryItemId,
            @Param("startDate") Instant startDate,
            @Param("endDate") Instant endDate
    );

    // Calculate net stock movement
    //
    // Used for inventory reconciliation.

    @Query("""
            SELECT COALESCE(SUM(m.quantity), 0)
            FROM StockMovement m
            WHERE m.businessId = :businessId
            AND m.inventoryItemId = :inventoryItemId
            """)
    BigDecimal calculateNetStockMovement(
            @Param("businessId") Long businessId,
            @Param("inventoryItemId") Long inventoryItemId
    );

}
