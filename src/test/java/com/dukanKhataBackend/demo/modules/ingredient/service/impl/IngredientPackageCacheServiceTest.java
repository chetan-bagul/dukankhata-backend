package com.dukanKhataBackend.demo.modules.ingredient.cache;

import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientPackageResponse;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.ingredient.mapper.IngredientPackageMapper;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
class IngredientPackageCacheServiceTest {


    // =====================================================
    // 1. MOCK DEPENDENCIES
    // =====================================================

    @Mock
    private IngredientPackageRepository packageRepository;

    @Mock
    private IngredientPackageMapper packageMapper;

    @InjectMocks
    private IngredientPackageCacheService packageCacheService;


    // =====================================================
    // 2. TEST DATA
    // =====================================================

    private static final Long BUSINESS_ID = 1L;

    private static final Long INGREDIENT_ID = 5L;

    private static final Long PACKAGE_ID = 10L;

    private IngredientPackage ingredientPackage;

    private IngredientPackageResponse packageResponse;


    // =====================================================
    // 3. PREPARE TEST DATA
    // =====================================================

    @BeforeEach
    void setUp() {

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


    // =====================================================
    // TEST 1: GET ALL INGREDIENT PACKAGES
    // =====================================================

    @Test
    @DisplayName("Should retrieve all ingredient packages")
    void shouldGetAllIngredientPackages() {

        // Arrange

        when(packageRepository
                .findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
                        BUSINESS_ID,
                        INGREDIENT_ID
                ))
                .thenReturn(List.of(ingredientPackage));

        when(packageMapper.toResponse(ingredientPackage))
                .thenReturn(packageResponse);


        // Act

        List<IngredientPackageResponse> result =
                packageCacheService.getAllPackages(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );


        // Assert

        assertNotNull(result);

        assertEquals(1, result.size());

        assertSame(packageResponse, result.get(0));


        // Verify repository and mapper interactions

        verify(packageRepository, times(1))
                .findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        verify(packageMapper, times(1))
                .toResponse(ingredientPackage);
    }


    // =====================================================
    // TEST 2: GET EMPTY PACKAGE LIST
    // =====================================================

    @Test
    @DisplayName("Should return empty list when packages do not exist")
    void shouldReturnEmptyPackageList() {

        // Arrange

        when(packageRepository
                .findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
                        BUSINESS_ID,
                        INGREDIENT_ID
                ))
                .thenReturn(List.of());


        // Act

        List<IngredientPackageResponse> result =
                packageCacheService.getAllPackages(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );


        // Assert

        assertNotNull(result);

        assertTrue(result.isEmpty());


        // Verify

        verify(packageRepository, times(1))
                .findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        verifyNoInteractions(packageMapper);
    }


    // =====================================================
    // TEST 3: GET PACKAGE DETAILS
    // =====================================================

    @Test
    @DisplayName("Should retrieve ingredient package by ID")
    void shouldGetIngredientPackageById() {

        // Arrange

        when(packageRepository
                .findByIdAndBusinessIdAndIngredientId(
                        PACKAGE_ID,
                        BUSINESS_ID,
                        INGREDIENT_ID
                ))
                .thenReturn(Optional.of(ingredientPackage));

        when(packageMapper.toResponse(ingredientPackage))
                .thenReturn(packageResponse);


        // Act

        IngredientPackageResponse result =
                packageCacheService.getPackageById(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        PACKAGE_ID
                );


        // Assert

        assertNotNull(result);

        assertSame(packageResponse, result);


        // Verify

        verify(packageRepository, times(1))
                .findByIdAndBusinessIdAndIngredientId(
                        PACKAGE_ID,
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        verify(packageMapper, times(1))
                .toResponse(ingredientPackage);
    }


    // =====================================================
    // TEST 4: PACKAGE NOT FOUND
    // =====================================================

    @Test
    @DisplayName("Should throw exception when package does not exist")
    void shouldThrowExceptionWhenPackageNotFound() {

        // Arrange

        Long missingPackageId = 999L;

        when(packageRepository
                .findByIdAndBusinessIdAndIngredientId(
                        missingPackageId,
                        BUSINESS_ID,
                        INGREDIENT_ID
                ))
                .thenReturn(Optional.empty());


        // Act and Assert

        ResourceNotFoundException exception =
                assertThrows(
                        ResourceNotFoundException.class,
                        () -> packageCacheService.getPackageById(
                                BUSINESS_ID,
                                INGREDIENT_ID,
                                missingPackageId
                        )
                );

        assertEquals(
                "Ingredient package not found",
                exception.getMessage()
        );


        // Verify

        verify(packageRepository, times(1))
                .findByIdAndBusinessIdAndIngredientId(
                        missingPackageId,
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        verifyNoInteractions(packageMapper);
    }


    // =====================================================
    // TEST 5: ACTIVE AND ARCHIVED PACKAGES
    // =====================================================

    @Test
    @DisplayName("Should retrieve both active and archived packages")
    void shouldReturnActiveAndArchivedPackages() {

        // Arrange

        IngredientPackage archivedPackage =
                IngredientPackage.builder()
                        .id(11L)
                        .businessId(BUSINESS_ID)
                        .ingredientId(INGREDIENT_ID)
                        .packageName("Old Tea Powder Packet")
                        .quantityPerPackage(new BigDecimal("100"))
                        .baseUnit(BaseUnit.GRAM)
                        .active(false)
                        .build();

        IngredientPackageResponse archivedResponse =
                mock(IngredientPackageResponse.class);

        when(packageResponse.active())
                .thenReturn(true);

        when(archivedResponse.active())
                .thenReturn(false);

        when(packageRepository
                .findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
                        BUSINESS_ID,
                        INGREDIENT_ID
                ))
                .thenReturn(
                        List.of(
                                ingredientPackage,
                                archivedPackage
                        )
                );

        when(packageMapper.toResponse(ingredientPackage))
                .thenReturn(packageResponse);

        when(packageMapper.toResponse(archivedPackage))
                .thenReturn(archivedResponse);


        // Act

        List<IngredientPackageResponse> result =
                packageCacheService.getAllPackages(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );


        // Assert

        assertEquals(2, result.size());

        assertTrue(result.get(0).active());

        assertFalse(result.get(1).active());


        // Verify

        verify(packageMapper, times(1))
                .toResponse(ingredientPackage);

        verify(packageMapper, times(1))
                .toResponse(archivedPackage);
    }


    // =====================================================
    // TEST 6: BUSINESS AND INGREDIENT ISOLATION PARAMETERS
    // =====================================================

    @Test
    @DisplayName("Should query packages using correct business and ingredient IDs")
    void shouldUseCorrectBusinessAndIngredientIds() {

        // Arrange

        Long anotherBusinessId = 2L;

        Long anotherIngredientId = 8L;

        when(packageRepository
                .findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
                        anotherBusinessId,
                        anotherIngredientId
                ))
                .thenReturn(List.of());


        // Act

        List<IngredientPackageResponse> result =
                packageCacheService.getAllPackages(
                        anotherBusinessId,
                        anotherIngredientId
                );


        // Assert

        assertNotNull(result);

        assertTrue(result.isEmpty());


        // Verify correct business and ingredient parameters

        verify(packageRepository, times(1))
                .findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
                        anotherBusinessId,
                        anotherIngredientId
                );


        // Verify original business data was not queried

        verify(packageRepository, never())
                .findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        verifyNoInteractions(packageMapper);
    }
}