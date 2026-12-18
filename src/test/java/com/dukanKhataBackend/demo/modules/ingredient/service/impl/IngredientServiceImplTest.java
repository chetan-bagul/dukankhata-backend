package com.dukanKhataBackend.demo.modules.ingredient.service.impl;

import com.dukanKhataBackend.demo.modules.inventory.cache.InventoryCacheService;
import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.common.exception.DuplicateResourceException;
import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.ingredient.cache.IngredientCacheService;

import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.UpdateIngredientRequest;
import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientResponse;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;

import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import com.dukanKhataBackend.demo.modules.ingredient.mapper.IngredientMapper;

import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;

import com.dukanKhataBackend.demo.modules.recipe.repository.RecipeIngredientRepository;
import com.dukanKhataBackend.demo.modules.recipe.security.RecipeBusinessAccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IngredientServiceImplTest {

    @Mock
    private IngredientRepository ingredientRepository;

    @Mock
    private IngredientPackageRepository packageRepository;

    @Mock
    private RecipeIngredientRepository recipeIngredientRepository;

    @Mock
    private IngredientMapper ingredientMapper;

    @Mock
    private RecipeBusinessAccess businessAccess;

    @Mock
    private IngredientCacheService ingredientCacheService;

    @Mock
    private InventoryCacheService inventoryCacheService;

    @InjectMocks
    private IngredientServiceImpl ingredientService;


    private static final Long BUSINESS_ID = 1L;

    private static final Long INGREDIENT_ID = 10L;

    private Ingredient ingredient;

    private IngredientResponse ingredientResponse;


    @BeforeEach
    void setUp() {

        ingredient = Ingredient.builder()
                .id(INGREDIENT_ID)
                .businessId(BUSINESS_ID)
                .name("Milk")
                .baseUnit(BaseUnit.ML)
                .active(true)
                .build();

        ingredientResponse = IngredientResponse.builder()
                .id(INGREDIENT_ID)
                .businessId(BUSINESS_ID)
                .name("Milk")
                .baseUnit(BaseUnit.ML)
                .active(true)
                .build();
    }


    // =====================================================
    // TEST 1: CREATE INGREDIENT AND EVICT LIST
    // =====================================================

    @Test
    void createIngredientSuccessfully() {

        CreateIngredientRequest request =
                new CreateIngredientRequest(
                        "Milk",
                        BaseUnit.ML
                );

        when(
                ingredientRepository
                        .existsByBusinessIdAndNormalizedName(
                                BUSINESS_ID,
                                "Milk"
                        )
        ).thenReturn(false);

        when(
                ingredientMapper.toEntity(
                        request,
                        BUSINESS_ID
                )
        ).thenReturn(ingredient);

        when(
                ingredientRepository.saveAndFlush(ingredient)
        ).thenReturn(ingredient);

        when(
                ingredientMapper.toResponse(ingredient)
        ).thenReturn(ingredientResponse);


        IngredientResponse result =
                ingredientService.createIngredient(
                        BUSINESS_ID,
                        request
                );

        assertNotNull(result);
        assertEquals("Milk", result.name());

        InOrder order = inOrder(
                businessAccess,
                ingredientRepository,
                ingredientCacheService
        );

        order.verify(businessAccess)
                .lockActiveBusiness(BUSINESS_ID);

        order.verify(ingredientRepository)
                .saveAndFlush(ingredient);

        order.verify(ingredientCacheService)
                .evictIngredientList(BUSINESS_ID);
    }


    // =====================================================
    // TEST 2: REJECT DUPLICATE INGREDIENT
    // =====================================================

    @Test
    void rejectDuplicateIngredient() {

        CreateIngredientRequest request =
                new CreateIngredientRequest(
                        "Milk",
                        BaseUnit.ML
                );

        when(
                ingredientRepository
                        .existsByBusinessIdAndNormalizedName(
                                BUSINESS_ID,
                                "Milk"
                        )
        ).thenReturn(true);

        assertThrows(
                DuplicateResourceException.class,
                () -> ingredientService.createIngredient(
                        BUSINESS_ID,
                        request
                )
        );

        verify(ingredientRepository, never())
                .saveAndFlush(any(Ingredient.class));

        verifyNoInteractions(ingredientCacheService);
    }


    // =====================================================
    // TEST 3: REJECT BLANK INGREDIENT NAME
    // =====================================================

    @Test
    void rejectBlankIngredientName() {

        CreateIngredientRequest request =
                new CreateIngredientRequest(
                        "   ",
                        BaseUnit.ML
                );

        assertThrows(
                BusinessException.class,
                () -> ingredientService.createIngredient(
                        BUSINESS_ID,
                        request
                )
        );

        verifyNoInteractions(ingredientRepository);
        verifyNoInteractions(ingredientCacheService);
    }


    // =====================================================
    // TEST 4: REJECT UNAUTHORIZED BUSINESS
    // =====================================================

    @Test
    void rejectUnauthorizedBusinessBeforeCacheAccess() {

        doThrow(
                new ResourceNotFoundException(
                        "Business not found"
                )
        ).when(businessAccess)
                .requireOwnedBusiness(BUSINESS_ID);

        assertThrows(
                ResourceNotFoundException.class,
                () -> ingredientService.getAllIngredients(
                        BUSINESS_ID,
                        null
                )
        );

        verifyNoInteractions(ingredientCacheService);
        verifyNoInteractions(ingredientRepository);
    }


    // =====================================================
    // TEST 5: PROTECT ACTIVE RECIPE INGREDIENT
    // =====================================================

    @Test
    void rejectArchiveWhenUsedInActiveRecipe() {

        when(
                ingredientRepository.findByIdAndBusinessId(
                        INGREDIENT_ID,
                        BUSINESS_ID
                )
        ).thenReturn(Optional.of(ingredient));

        when(
                recipeIngredientRepository
                        .isIngredientUsedInActiveRecipe(
                                BUSINESS_ID,
                                INGREDIENT_ID
                        )
        ).thenReturn(true);

        assertThrows(
                BusinessException.class,
                () -> ingredientService.archiveIngredient(
                        BUSINESS_ID,
                        INGREDIENT_ID
                )
        );

        assertTrue(ingredient.isActive());

        verify(ingredientRepository, never())
                .saveAndFlush(any(Ingredient.class));

        verifyNoInteractions(packageRepository);
        verifyNoInteractions(ingredientCacheService);
    }


    // =====================================================
    // TEST 6: MISSING INGREDIENT
    // =====================================================

    @Test
    void rejectMissingIngredient() {

        when(
                ingredientCacheService.getIngredientById(
                        BUSINESS_ID,
                        INGREDIENT_ID
                )
        ).thenThrow(
                new ResourceNotFoundException(
                        "Ingredient not found"
                )
        );

        assertThrows(
                ResourceNotFoundException.class,
                () -> ingredientService.getIngredientById(
                        BUSINESS_ID,
                        INGREDIENT_ID
                )
        );

        verify(businessAccess)
                .requireOwnedBusiness(BUSINESS_ID);
    }


    // =====================================================
    // TEST 7: READ INGREDIENT LIST THROUGH CACHE
    // =====================================================

    @Test
    void getAllIngredientsThroughCache() {

        when(
                ingredientCacheService.getAllIngredients(
                        BUSINESS_ID
                )
        ).thenReturn(List.of(ingredientResponse));

        List<IngredientResponse> result =
                ingredientService.getAllIngredients(
                        BUSINESS_ID,
                        null
                );

        assertEquals(1, result.size());
        assertEquals("Milk", result.getFirst().name());

        InOrder order = inOrder(
                businessAccess,
                ingredientCacheService
        );

        order.verify(businessAccess)
                .requireOwnedBusiness(BUSINESS_ID);

        order.verify(ingredientCacheService)
                .getAllIngredients(BUSINESS_ID);

        verifyNoInteractions(ingredientRepository);
    }


    // =====================================================
    // TEST 8: FILTER ACTIVE AND ARCHIVED INGREDIENTS
    // =====================================================

    @Test
    void filterCachedIngredientsByActiveStatus() {

        IngredientResponse archivedIngredient =
                IngredientResponse.builder()
                        .id(11L)
                        .businessId(BUSINESS_ID)
                        .name("Old Sugar")
                        .baseUnit(BaseUnit.GRAM)
                        .active(false)
                        .build();

        when(
                ingredientCacheService.getAllIngredients(
                        BUSINESS_ID
                )
        ).thenReturn(
                List.of(
                        ingredientResponse,
                        archivedIngredient
                )
        );

        List<IngredientResponse> activeIngredients =
                ingredientService.getAllIngredients(
                        BUSINESS_ID,
                        true
                );

        List<IngredientResponse> archivedIngredients =
                ingredientService.getAllIngredients(
                        BUSINESS_ID,
                        false
                );

        assertEquals(1, activeIngredients.size());
        assertTrue(activeIngredients.getFirst().active());

        assertEquals(1, archivedIngredients.size());
        assertFalse(archivedIngredients.getFirst().active());

        verifyNoInteractions(ingredientRepository);
    }


    // =====================================================
    // TEST 9: READ INGREDIENT DETAILS THROUGH CACHE
    // =====================================================

    @Test
    void getIngredientDetailsThroughCache() {

        when(
                ingredientCacheService.getIngredientById(
                        BUSINESS_ID,
                        INGREDIENT_ID
                )
        ).thenReturn(ingredientResponse);

        IngredientResponse result =
                ingredientService.getIngredientById(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        assertEquals(INGREDIENT_ID, result.id());

        InOrder order = inOrder(
                businessAccess,
                ingredientCacheService
        );

        order.verify(businessAccess)
                .requireOwnedBusiness(BUSINESS_ID);

        order.verify(ingredientCacheService)
                .getIngredientById(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        verifyNoInteractions(ingredientRepository);
    }


    // =====================================================
    // TEST 10: UPDATE AND EVICT INGREDIENT CACHES
    // =====================================================

    @Test
    void updateIngredientAndEvictCaches() {

        UpdateIngredientRequest request =
                new UpdateIngredientRequest(
                        "Full Cream Milk"
                );

        when(
                ingredientRepository.findByIdAndBusinessId(
                        INGREDIENT_ID,
                        BUSINESS_ID
                )
        ).thenReturn(Optional.of(ingredient));

        when(
                ingredientRepository
                        .existsByBusinessIdAndNormalizedNameExcludingIngredient(
                                BUSINESS_ID,
                                "Full Cream Milk",
                                INGREDIENT_ID
                        )
        ).thenReturn(false);

        when(
                ingredientRepository.saveAndFlush(ingredient)
        ).thenReturn(ingredient);

        when(
                ingredientMapper.toResponse(ingredient)
        ).thenAnswer(invocation ->
                IngredientResponse.builder()
                        .id(INGREDIENT_ID)
                        .businessId(BUSINESS_ID)
                        .name(ingredient.getName())
                        .baseUnit(ingredient.getBaseUnit())
                        .active(ingredient.isActive())
                        .build()
        );

        IngredientResponse result =
                ingredientService.updateIngredient(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        request
                );

        assertEquals(
                "Full Cream Milk",
                result.name()
        );

        assertEquals(
                BaseUnit.ML,
                result.baseUnit()
        );

        InOrder order = inOrder(
                ingredientRepository,
                ingredientCacheService
        );

        order.verify(ingredientRepository)
                .saveAndFlush(ingredient);

        order.verify(ingredientCacheService)
                .evictIngredientCaches(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );
        verify(inventoryCacheService).evictInventoryCaches(BUSINESS_ID);
    }


    // =====================================================
    // TEST 11: ARCHIVE INGREDIENT AND RELATED PACKAGES
    // =====================================================

    @Test
    void archiveIngredientAndEvictRelatedCaches() {

        Long packageId = 21L;

        IngredientPackage ingredientPackage =
                IngredientPackage.builder()
                        .id(packageId)
                        .businessId(BUSINESS_ID)
                        .ingredientId(INGREDIENT_ID)
                        .packageName("Milk Pouch")
                        .baseUnit(BaseUnit.ML)
                        .active(true)
                        .build();

        when(
                ingredientRepository.findByIdAndBusinessId(
                        INGREDIENT_ID,
                        BUSINESS_ID
                )
        ).thenReturn(Optional.of(ingredient));

        when(
                recipeIngredientRepository
                        .isIngredientUsedInActiveRecipe(
                                BUSINESS_ID,
                                INGREDIENT_ID
                        )
        ).thenReturn(false);

        when(
                packageRepository
                        .findAllByBusinessIdAndIngredientIdAndActiveOrderByPackageNameAsc(
                                BUSINESS_ID,
                                INGREDIENT_ID,
                                true
                        )
        ).thenReturn(List.of(ingredientPackage));

        when(
                ingredientRepository.saveAndFlush(ingredient)
        ).thenReturn(ingredient);

        when(
                ingredientMapper.toResponse(ingredient)
        ).thenAnswer(invocation ->
                IngredientResponse.builder()
                        .id(INGREDIENT_ID)
                        .businessId(BUSINESS_ID)
                        .name(ingredient.getName())
                        .baseUnit(BaseUnit.ML)
                        .active(ingredient.isActive())
                        .build()
        );

        IngredientResponse result =
                ingredientService.archiveIngredient(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        assertFalse(result.active());
        assertFalse(ingredient.isActive());
        assertFalse(ingredientPackage.isActive());

        verify(packageRepository)
                .saveAll(List.of(ingredientPackage));

        verify(ingredientCacheService)
                .evictIngredientCaches(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );
        verify(inventoryCacheService).evictInventoryCaches(BUSINESS_ID);

        verify(ingredientCacheService)
                .evictArchivedPackageCaches(
                        BUSINESS_ID,
                        INGREDIENT_ID,
                        packageId
                );
    }


    // =====================================================
    // TEST 12: RESTORE INGREDIENT AND EVICT CACHES
    // =====================================================

    @Test
    void restoreIngredientAndEvictCaches() {

        ingredient.setActive(false);

        when(
                ingredientRepository.findByIdAndBusinessId(
                        INGREDIENT_ID,
                        BUSINESS_ID
                )
        ).thenReturn(Optional.of(ingredient));

        when(
                ingredientRepository.saveAndFlush(ingredient)
        ).thenReturn(ingredient);

        when(
                ingredientMapper.toResponse(ingredient)
        ).thenReturn(ingredientResponse);

        IngredientResponse result =
                ingredientService.restoreIngredient(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        assertTrue(result.active());
        assertTrue(ingredient.isActive());

        verify(ingredientCacheService)
                .evictIngredientCaches(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );
        verify(inventoryCacheService).evictInventoryCaches(BUSINESS_ID);

        // Restoring ingredient must not restore packages.

        verifyNoInteractions(packageRepository);
    }
}