
package com.dukanKhataBackend.demo.modules.business.repository;

import com.dukanKhataBackend.demo.modules.business.entity.Business;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

import java.util.List;
import java.util.Optional;

@Repository
public interface BusinessRepository
        extends JpaRepository<Business, Long> {

    List<Business> findAllByOwnerIdOrderByCreatedAtDesc(
            Long ownerId
    );

    Optional<Business> findByIdAndOwnerId(
            Long id,
            Long ownerId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT b
        FROM Business b
        WHERE b.id = :businessId
        AND b.ownerId = :ownerId
        """)
    Optional<Business> findOwnedBusinessForUpdate(
            @Param("businessId") Long businessId,
            @Param("ownerId") Long ownerId
    );
}
