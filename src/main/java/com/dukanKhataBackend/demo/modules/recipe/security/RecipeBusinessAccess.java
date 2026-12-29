package com.dukanKhataBackend.demo.modules.recipe.security;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.business.entity.Business;
import com.dukanKhataBackend.demo.modules.business.repository.BusinessRepository;
import com.dukanKhataBackend.demo.modules.business.service.BusinessService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class RecipeBusinessAccess {

    private final BusinessService businessService;

    private final BusinessRepository businessRepository;

    private final EntityManager entityManager;

    // Validate business ownership for read operations

    public Business requireOwnedBusiness(
            Long businessId
    ) {

        return businessService.requireOwnedBusiness(
                businessId
        );
    }

    // Validate ownership and active business status

    public Business requireActiveBusiness(
            Long businessId
    ) {

        Business business =
                requireOwnedBusiness(businessId);

        validateActiveStatus(business);

        return business;
    }

    // Lock the business during management write operations

    @Transactional(propagation = Propagation.MANDATORY)
    public Business lockActiveBusiness(
            Long businessId
    ) {

        Business ownedBusiness =
                requireOwnedBusiness(businessId);

        Business lockedBusiness =
                businessRepository
                        .findOwnedBusinessForUpdate(
                                businessId,
                                ownedBusiness.getOwnerId()
                        )
                        .orElseThrow(
                                () -> new ResourceNotFoundException(
                                        "Business not found"
                                )
                        );

        // Refresh the entity after acquiring the lock
        // to avoid using an outdated managed entity

        entityManager.refresh(
                lockedBusiness,
                LockModeType.PESSIMISTIC_WRITE
        );

        validateActiveStatus(lockedBusiness);

        return lockedBusiness;
    }

    // Common active business validation

    private void validateActiveStatus(
            Business business
    ) {

        if (!business.isActive()) {

            throw new BusinessException(
                    "Business is not active"
            );
        }
    }
}
