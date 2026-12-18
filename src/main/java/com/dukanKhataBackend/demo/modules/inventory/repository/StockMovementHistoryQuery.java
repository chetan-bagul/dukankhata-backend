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


    // =====================================================
    // 1. GET STOCK MOVEMENTS WITH DYNAMIC FILTERS
    // =====================================================

    public Page<StockMovement> findMovements(

            Long businessId,

            Long inventoryItemId,

            StockMovementType movementType,

            Instant startInclusive,

            Instant endExclusive,

            Pageable pageable

    ) {

        // =================================================
        // 2. CREATE BASE QUERY
        // =================================================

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


        // =================================================
        // 3. FILTER BY INVENTORY ITEM ID
        // =================================================

        if (inventoryItemId != null) {

            where.append(

                    " AND m.inventoryItemId = :itemId"

            );

            parameters.put(
                    "itemId",
                    inventoryItemId
            );
        }


        // =================================================
        // 4. FILTER BY STOCK MOVEMENT TYPE
        // =================================================

        if (movementType != null) {

            where.append(

                    " AND m.movementType = :movementType"

            );

            parameters.put(
                    "movementType",
                    movementType
            );
        }


        // =================================================
        // 5. FILTER BY START DATE
        // =================================================

        if (startInclusive != null) {

            where.append(

                    " AND m.createdAt >= :startDate"

            );

            parameters.put(
                    "startDate",
                    startInclusive
            );
        }


        // =================================================
        // 6. FILTER BY END DATE
        // =================================================

        if (endExclusive != null) {

            where.append(

                    " AND m.createdAt < :endDate"

            );

            parameters.put(
                    "endDate",
                    endExclusive
            );
        }


        // =================================================
        // 7. CREATE DATA QUERY
        // =================================================

        TypedQuery<StockMovement> dataQuery =
                entityManager.createQuery(

                        "SELECT m"

                                + where

                                + " ORDER BY m.createdAt DESC, m.id DESC",

                        StockMovement.class
                );


        // =================================================
        // 8. CREATE COUNT QUERY
        // =================================================

        TypedQuery<Long> countQuery =
                entityManager.createQuery(

                        "SELECT COUNT(m)"

                                + where,

                        Long.class
                );


        // =================================================
        // 9. BIND QUERY PARAMETERS
        // =================================================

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


        // =================================================
        // 10. APPLY PAGINATION
        // =================================================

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


        // =================================================
        // 11. GET TOTAL NUMBER OF MATCHING RECORDS
        // =================================================

        Long totalRecords =
                countQuery.getSingleResult();


        // =================================================
        // 12. RETURN PAGINATED RESULT
        // =================================================

        return new PageImpl<>(

                movements,

                pageable,

                totalRecords
        );
    }
}