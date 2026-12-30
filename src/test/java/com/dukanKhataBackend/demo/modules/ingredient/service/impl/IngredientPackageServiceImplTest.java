package com.dukanKhataBackend.demo.modules.ingredient.service.impl;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.ingredient.cache.IngredientPackageCacheService;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientPackageResponse;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import com.dukanKhataBackend.demo.modules.ingredient.mapper.IngredientPackageMapper;

import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;

import com.dukanKhataBackend.demo.modules.recipe.security.RecipeBusinessAccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IngredientPackageServiceImplTest {

    // Mock dependencies

    @Mock
    private IngredientRepository ingredientRepository;

    @Mock
    private IngredientPackageRepository packageRepository;

    @Mock
    private IngredientPackageMapper packageMapper;

    @Mock
    private RecipeBusinessAccess businessAccess;

    @Mock
    private IngredientPackageCacheService packageCacheService;

    @InjectMocks
    private IngredientPackageServiceImpl packageService;

    // Test data

    private static final Long BUSINESS_ID = 1L;
    private static final Long INGREDIENT_ID = 5L;
    private static final Long PACKAGE_ID = 10L;

    private Ingredient ingredient;

    private IngredientPackage ingredientPackage;

    private IngredientPackageResponse packageResponse;

    // Prepare test data

    @BeforeEach
    void setUp() {

        ingredient = Ingredient.builder()
                .id(INGREDIENT_ID)
                .businessId(BUSINESS_ID)
                .name("Tea Powder")
                .baseUnit(BaseUnit.GRAM)
                .active(true)
                .build();

        ingredientPackage = IngredientPackage.builder()
                .id(PACKAGE_ID)
                .businessId(BUSINESS_ID)
                .ingredientId(INGREDIENT_ID)
                .packageName("Small Tea Powder Packet")
                .quantityPerPackage(new BigDecimal("50"))
                .baseUnit(BaseUnit.GRAM)
                .active(true)
                .build();

        packageResponse = mock(
                IngredientPackageResponse.class
        );
    }

    // Test 1: create package and invalidate list cache

    @Test
    @DisplayName("Should create package and invalidate list cache")
    void shouldCreatePackageAndInvalidateListCache() {

        // Arrange

        mockExistingIngredient();

        CreateIngredientPackageRequest request =
                createRequest(
                        "Small Tea Powder Packet",
                        "50"
                );

        // Return an entity that already contains its ID.
        // No setId() method is required.

        when(packageRepository.saveAndFlush(
                any(IngredientPackage.class)
        )).thenReturn(ingredientPackage);

        when(packageMapper.toResponse(ingredientPackage))
                .thenReturn(packageResponse);

        // Act

        IngredientPackageResponse result =
                packageService.createPackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        request
                );

        // Assert

        assertSame(packageResponse, result);

        // Verify values submitted to the repository.

        verify(packageRepository).saveAndFlush(
                argThat(savedPackage ->
                        BUSINESS_ID.equals(
                                savedPackage.getBusinessId()
                        )
                                && INGREDIENT_ID.equals(
                                savedPackage.getIngredientId()
                        )
                                && "Small Tea Powder Packet".equals(
                                savedPackage.getPackageName()
                        )
                                && new BigDecimal("50").compareTo(
                                savedPackage.getQuantityPerPackage()
                        ) == 0
                                && savedPackage.getBaseUnit() == BaseUnit.GRAM
                                && savedPackage.isActive()
                )
        );

        // Verify execution order.

        InOrder order = inOrder(
                businessAccess,
                packageRepository,
                packageCacheService
        );

        order.verify(businessAccess)
                .lockActiveBusiness(BUSINESS_ID);

        order.verify(packageRepository)
                .saveAndFlush(any(IngredientPackage.class));

        order.verify(packageCacheService)
                .evictPackageList(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        verifyNoMoreInteractions(packageCacheService);
    }

    // Test 2: duplicate package creation

    @Test
    @DisplayName("Should reject duplicate package creation")
    void shouldRejectDuplicatePackageCreation() {

        mockExistingIngredient();

        CreateIngredientPackageRequest request =
                createRequest(
                        "Small Tea Powder Packet",
                        "50"
                );

        when(packageRepository
                .existsByBusinessIdAndIngredientIdAndNormalizedPackageName(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        "Small Tea Powder Packet"
                ))
                .thenReturn(true);

        assertThrows(
                DuplicateResourceException.class,
                () -> packageService.createPackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        request
                )
        );

        verify(packageRepository, never())
                .saveAndFlush(any(IngredientPackage.class));

        verifyNoInteractions(packageCacheService);
    }

    // Test 3: invalid package quantity

    @Test
    @DisplayName("Should reject zero package quantity")
    void shouldRejectInvalidPackageQuantity() {

        mockExistingIngredient();

        CreateIngredientPackageRequest request =
                createRequest(
                        "Small Tea Powder Packet",
                        "0"
                );

        assertThrows(
                BusinessException.class,
                () -> packageService.createPackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        request
                )
        );

        verifyNoInteractions(packageRepository);
        verifyNoInteractions(packageCacheService);
    }

    // Test 4: create under archived ingredient

    @Test
    @DisplayName("Should reject creation under archived ingredient")
    void shouldRejectCreationUnderArchivedIngredient() {

        ingredient.setActive(false);

        mockExistingIngredient();

        CreateIngredientPackageRequest request =
                mock(CreateIngredientPackageRequest.class);

        assertThrows(
                BusinessException.class,
                () -> packageService.createPackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        request
                )
        );

        verifyNoInteractions(packageRepository);
        verifyNoInteractions(packageCacheService);
    }

    // Test 5: get all packages through cache

    @Test
    @DisplayName("Should retrieve all packages through cache service")
    void shouldGetAllPackagesThroughCache() {

        mockExistingIngredient();

        when(packageCacheService.getAllPackages(
                BUSINESS_ID,
                INGREDIENT_ID
        )).thenReturn(List.of(packageResponse));

        List<IngredientPackageResponse> result =
                packageService.getAllPackages(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        null
                );

        assertEquals(1, result.size());
        assertSame(packageResponse, result.get(0));

        InOrder order = inOrder(
                businessAccess,
                ingredientRepository,
                packageCacheService
        );

        order.verify(businessAccess)
                .requireOwnedBusiness(BUSINESS_ID);

        order.verify(ingredientRepository)
                .findByIdAndBusinessId(
                        INGREDIENT_ID,
                        BUSINESS_ID
                );

        order.verify(packageCacheService)
                .getAllPackages(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        verifyNoInteractions(packageRepository);
        verifyNoInteractions(packageMapper);
    }

    // Test 6: get active packages

    @Test
    @DisplayName("Should return only active packages")
    void shouldGetActivePackages() {

        mockExistingIngredient();

        IngredientPackageResponse archivedResponse =
                mock(IngredientPackageResponse.class);

        when(packageResponse.active())
                .thenReturn(true);

        when(archivedResponse.active())
                .thenReturn(false);

        when(packageCacheService.getAllPackages(
                BUSINESS_ID,
                INGREDIENT_ID
        )).thenReturn(
                List.of(
                        packageResponse,
                        archivedResponse
                )
        );

        List<IngredientPackageResponse> result =
                packageService.getAllPackages(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        true
                );

        assertEquals(1, result.size());
        assertSame(packageResponse, result.get(0));
        assertTrue(result.get(0).active());

        verifyNoInteractions(packageRepository);
    }

    // Test 7: get archived packages

    @Test
    @DisplayName("Should return only archived packages")
    void shouldGetArchivedPackages() {

        mockExistingIngredient();

        IngredientPackageResponse archivedResponse =
                mock(IngredientPackageResponse.class);

        when(packageResponse.active())
                .thenReturn(true);

        when(archivedResponse.active())
                .thenReturn(false);

        when(packageCacheService.getAllPackages(
                BUSINESS_ID,
                INGREDIENT_ID
        )).thenReturn(
                List.of(
                        packageResponse,
                        archivedResponse
                )
        );

        List<IngredientPackageResponse> result =
                packageService.getAllPackages(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        false
                );

        assertEquals(1, result.size());
        assertSame(archivedResponse, result.get(0));
        assertFalse(result.get(0).active());

        verifyNoInteractions(packageRepository);
    }

    // Test 8: get package details through cache

    @Test
    @DisplayName("Should retrieve package details through cache")
    void shouldGetPackageDetailsThroughCache() {

        mockExistingIngredient();

        when(packageCacheService.getPackageById(
                BUSINESS_ID,
                INGREDIENT_ID,
                PACKAGE_ID
        )).thenReturn(packageResponse);

        IngredientPackageResponse result =
                packageService.getPackageById(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                );

        assertSame(packageResponse, result);

        InOrder order = inOrder(
                businessAccess,
                ingredientRepository,
                packageCacheService
        );

        order.verify(businessAccess)
                .requireOwnedBusiness(BUSINESS_ID);

        order.verify(ingredientRepository)
                .findByIdAndBusinessId(
                        INGREDIENT_ID,
                        BUSINESS_ID
                );

        order.verify(packageCacheService)
                .getPackageById(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                );

        verifyNoInteractions(packageRepository);
    }

    // Test 9: unauthorized business access

    @Test
    @DisplayName("Should reject unauthorized business before cache access")
    void shouldRejectUnauthorizedBusiness() {

        Long unauthorizedBusinessId = 999L;

        doThrow(
                new ResourceNotFoundException(
                        "Business not found"
                )
        ).when(businessAccess)
                .requireOwnedBusiness(
                        unauthorizedBusinessId
                );

        assertThrows(
                ResourceNotFoundException.class,
                () -> packageService.getAllPackages(
                        unauthorizedBusinessId,
                        INGREDIENT_ID,
                        null
                )
        );

        verifyNoInteractions(ingredientRepository);
        verifyNoInteractions(packageRepository);
        verifyNoInteractions(packageCacheService);
        verifyNoInteractions(packageMapper);
    }

    // Test 10: parent ingredient not found

    @Test
    @DisplayName("Should reject request when parent ingredient is missing")
    void shouldRejectMissingIngredient() {

        when(ingredientRepository.findByIdAndBusinessId(
                INGREDIENT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> packageService.getPackageById(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                )
        );

        verifyNoInteractions(packageRepository);
        verifyNoInteractions(packageCacheService);
    }

    // Test 11: update package and invalidate caches

    @Test
    @DisplayName("Should update package and invalidate related caches")
    void shouldUpdatePackageAndInvalidateCaches() {

        mockExistingIngredient();
        mockExistingPackage();

        UpdateIngredientPackageRequest request =
                updateRequest(
                        "Updated Tea Powder Packet",
                        "60"
                );

        mockSuccessfulPackageSave();

        IngredientPackageResponse result =
                packageService.updatePackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID,
                        request
                );

        assertSame(packageResponse, result);

        assertEquals(
                "Updated Tea Powder Packet",
                ingredientPackage.getPackageName()
        );

        assertEquals(
                0,
                new BigDecimal("60").compareTo(
                        ingredientPackage.getQuantityPerPackage()
                )
        );

        assertEquals(
                BaseUnit.GRAM,
                ingredientPackage.getBaseUnit()
        );

        InOrder order = inOrder(
                businessAccess,
                packageRepository,
                packageCacheService
        );

        order.verify(businessAccess)
                .lockActiveBusiness(BUSINESS_ID);

        order.verify(packageRepository)
                .saveAndFlush(ingredientPackage);

        order.verify(packageCacheService)
                .evictPackageCaches(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                );

        verifyNoMoreInteractions(packageCacheService);
    }

    // Test 12: duplicate package update

    @Test
    @DisplayName("Should reject duplicate package name during update")
    void shouldRejectDuplicatePackageUpdate() {

        mockExistingIngredient();
        mockExistingPackage();

        UpdateIngredientPackageRequest request =
                updateRequest(
                        "Medium Tea Powder Packet",
                        "100"
                );

        when(packageRepository
                .existsByBusinessIdAndIngredientIdAndNormalizedPackageNameExcludingPackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        "Medium Tea Powder Packet",
                        PACKAGE_ID
                ))
                .thenReturn(true);

        assertThrows(
                DuplicateResourceException.class,
                () -> packageService.updatePackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID,
                        request
                )
        );

        assertEquals(
                "Small Tea Powder Packet",
                ingredientPackage.getPackageName()
        );

        assertEquals(
                0,
                new BigDecimal("50").compareTo(
                        ingredientPackage.getQuantityPerPackage()
                )
        );

        verify(packageRepository, never())
                .saveAndFlush(any(IngredientPackage.class));

        verifyNoInteractions(packageCacheService);
    }

    // Test 13: update archived package

    @Test
    @DisplayName("Should reject update of archived package")
    void shouldRejectUpdateOfArchivedPackage() {

        ingredientPackage.setActive(false);

        mockExistingIngredient();
        mockExistingPackage();

        UpdateIngredientPackageRequest request =
                mock(UpdateIngredientPackageRequest.class);

        assertThrows(
                BusinessException.class,
                () -> packageService.updatePackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID,
                        request
                )
        );

        verify(packageRepository, never())
                .saveAndFlush(any(IngredientPackage.class));

        verifyNoInteractions(packageCacheService);
    }

    // Test 14: archive package and invalidate caches

    @Test
    @DisplayName("Should archive package and invalidate related caches")
    void shouldArchivePackageAndInvalidateCaches() {

        mockExistingIngredient();
        mockExistingPackage();
        mockSuccessfulPackageSave();

        IngredientPackageResponse result =
                packageService.archivePackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                );

        assertSame(packageResponse, result);
        assertFalse(ingredientPackage.isActive());

        InOrder order = inOrder(
                businessAccess,
                packageRepository,
                packageCacheService
        );

        order.verify(businessAccess)
                .lockActiveBusiness(BUSINESS_ID);

        order.verify(packageRepository)
                .saveAndFlush(ingredientPackage);

        order.verify(packageCacheService)
                .evictPackageCaches(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                );

        verifyNoMoreInteractions(packageCacheService);
    }

    // Test 15: already archived package

    @Test
    @DisplayName("Should handle already archived package")
    void shouldHandleAlreadyArchivedPackage() {

        ingredientPackage.setActive(false);

        mockExistingIngredient();
        mockExistingPackage();

        when(packageMapper.toResponse(ingredientPackage))
                .thenReturn(packageResponse);

        IngredientPackageResponse result =
                packageService.archivePackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                );

        assertSame(packageResponse, result);
        assertFalse(ingredientPackage.isActive());

        verify(packageRepository, never())
                .saveAndFlush(any(IngredientPackage.class));

        verifyNoInteractions(packageCacheService);
    }

    // Test 16: restore package and invalidate caches

    @Test
    @DisplayName("Should restore package and invalidate related caches")
    void shouldRestorePackageAndInvalidateCaches() {

        ingredientPackage.setActive(false);

        mockExistingIngredient();
        mockExistingPackage();
        mockSuccessfulPackageSave();

        IngredientPackageResponse result =
                packageService.restorePackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                );

        assertSame(packageResponse, result);
        assertTrue(ingredientPackage.isActive());

        InOrder order = inOrder(
                businessAccess,
                packageRepository,
                packageCacheService
        );

        order.verify(businessAccess)
                .lockActiveBusiness(BUSINESS_ID);

        order.verify(packageRepository)
                .saveAndFlush(ingredientPackage);

        order.verify(packageCacheService)
                .evictPackageCaches(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                );

        verifyNoMoreInteractions(packageCacheService);
    }

    // Test 17: restore under archived ingredient

    @Test
    @DisplayName("Should reject restoration under archived ingredient")
    void shouldRejectRestoreUnderArchivedIngredient() {

        ingredient.setActive(false);
        ingredientPackage.setActive(false);

        mockExistingIngredient();

        assertThrows(
                BusinessException.class,
                () -> packageService.restorePackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                )
        );

        assertFalse(ingredientPackage.isActive());

        verifyNoInteractions(packageRepository);
        verifyNoInteractions(packageCacheService);
    }

    // Test 18: already active package

    @Test
    @DisplayName("Should handle already active package")
    void shouldHandleAlreadyActivePackage() {

        mockExistingIngredient();
        mockExistingPackage();

        when(packageMapper.toResponse(ingredientPackage))
                .thenReturn(packageResponse);

        IngredientPackageResponse result =
                packageService.restorePackage(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                );

        assertSame(packageResponse, result);
        assertTrue(ingredientPackage.isActive());

        verify(packageRepository, never())
                .saveAndFlush(any(IngredientPackage.class));

        verifyNoInteractions(packageCacheService);
    }

    // Reusable test helper methods

    private void mockExistingIngredient() {

        when(ingredientRepository.findByIdAndBusinessId(
                INGREDIENT_ID,
                BUSINESS_ID
        )).thenReturn(Optional.of(ingredient));
    }

    private void mockExistingPackage() {

        when(packageRepository
                .findByIdAndBusinessIdAndIngredientId(
                        PACKAGE_ID,
                        BUSINESS_ID,
                        INGREDIENT_ID
                ))
                .thenReturn(Optional.of(ingredientPackage));
    }

    private void mockSuccessfulPackageSave() {

        when(packageRepository.saveAndFlush(
                ingredientPackage
        )).thenReturn(ingredientPackage);

        when(packageMapper.toResponse(
                ingredientPackage
        )).thenReturn(packageResponse);
    }

    private CreateIngredientPackageRequest createRequest(
            String packageName,
            String quantity
    ) {

        CreateIngredientPackageRequest request =
                mock(CreateIngredientPackageRequest.class);

        when(request.packageName())
                .thenReturn(packageName);

        when(request.quantityPerPackage())
                .thenReturn(new BigDecimal(quantity));

        return request;
    }

    private UpdateIngredientPackageRequest updateRequest(
            String packageName,
            String quantity
    ) {

        UpdateIngredientPackageRequest request =
                mock(UpdateIngredientPackageRequest.class);

        when(request.packageName())
                .thenReturn(packageName);

        when(request.quantityPerPackage())
                .thenReturn(new BigDecimal(quantity));

        return request;
    }
}
