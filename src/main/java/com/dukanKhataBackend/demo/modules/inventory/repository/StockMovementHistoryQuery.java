package com.dukanKhataBackend.demo.modules.inventory.repository;

import com.dukanKhataBackend.demo.modules.inventory.entity.StockMovement;

import com.dukanKhataBackend.demo.modules.inventory.enums.StockMovementType;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import org.springframework.stereotype.Repository;

import java.time.Instant;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class StockMovementHistoryQuery {

    private final EntityManager entityManager;

    // Get stock movements with dynamic filters

    public Page<StockMovement> findMovements(

            Long businessId,

            Long inventoryItemId,

            StockMovementType movementType,

            Instant startInclusive,

            Instant endExclusive,

            Pageable pageable

    ) {

        // Create base query

        StringBuilder where = new StringBuilder(

                " FROM StockMovement m " +

                        "WHERE m.businessId = :businessId"

        );

        // Store query parameters separately.

        Map<String, Object> parameters =
                new HashMap<>();

        parameters.put(
                "businessId",
                businessId
        );

        // Filter by inventory item ID

        if (inventoryItemId != null) {

            where.append(

                    " AND m.inventoryItemId = :itemId"

            );

            parameters.put(
                    "itemId",
                    inventoryItemId
            );
        }

        // Filter by stock movement type

        if (movementType != null) {

            where.append(

                    " AND m.movementType = :movementType"

            );

            parameters.put(
                    "movementType",
                    movementType
            );
        }

        // Filter by start date

        if (startInclusive != null) {

            where.append(

                    " AND m.createdAt >= :startDate"

            );

            parameters.put(
                    "startDate",
                    startInclusive
            );
        }

        // Filter by end date

        if (endExclusive != null) {

            where.append(

                    " AND m.createdAt < :endDate"

            );

            parameters.put(
                    "endDate",
                    endExclusive
            );
        }

        // Create data query

        TypedQuery<StockMovement> dataQuery =
                entityManager.createQuery(

                        "SELECT m"

                                + where

                                + " ORDER BY m.createdAt DESC, m.id DESC",

                        StockMovement.class
                );

        // Create count query

        TypedQuery<Long> countQuery =
                entityManager.createQuery(

                        "SELECT COUNT(m)"

                                + where,

                        Long.class
                );

        // Bind query parameters

        parameters.forEach((name, value) -> {

            dataQuery.setParameter(
                    name,
                    value
            );

            countQuery.setParameter(
                    name,
                    value
            );

        });

        // Apply pagination

        List<StockMovement> movements =
                dataQuery

                        .setFirstResult(

                                Math.toIntExact(
                                        pageable.getOffset()
                                )
                        )

                        .setMaxResults(

                                pageable.getPageSize()
                        )

                        .getResultList();

        // Get total number of matching records

        Long totalRecords =
                countQuery.getSingleResult();

        // Return paginated result

        return new PageImpl<>(

                movements,

                pageable,

                totalRecords
        );
    }
}
