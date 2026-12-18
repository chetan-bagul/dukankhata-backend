package com.dukanKhataBackend.demo.modules.ingredient.cache;

import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;

import com.dukanKhataBackend.demo.modules.ingredient.dto.response.IngredientResponse;
import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;
import com.dukanKhataBackend.demo.modules.ingredient.mapper.IngredientMapper;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IngredientCacheServiceTest {

    @Mock
    private IngredientRepository ingredientRepository;

    @Mock
    private IngredientMapper ingredientMapper;

    @InjectMocks
    private IngredientCacheService ingredientCacheService;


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
    // TEST 1: LOAD INGREDIENT LIST
    // =====================================================

    @Test
    void loadIngredientListFromRepository() {

        when(
                ingredientRepository
                        .findAllByBusinessIdOrderByNameAsc(
                                BUSINESS_ID
                        )
        ).thenReturn(List.of(ingredient));

        when(
                ingredientMapper.toResponse(ingredient)
        ).thenReturn(ingredientResponse);

        List<IngredientResponse> result =
                ingredientCacheService.getAllIngredients(
                        BUSINESS_ID
                );

        assertEquals(1, result.size());
        assertEquals("Milk", result.getFirst().name());

        verify(ingredientRepository)
                .findAllByBusinessIdOrderByNameAsc(
                        BUSINESS_ID
                );
    }


    // =====================================================
    // TEST 2: LOAD INGREDIENT DETAILS
    // =====================================================

    @Test
    void loadIngredientDetailsFromRepository() {

        when(
                ingredientRepository.findByIdAndBusinessId(
                        INGREDIENT_ID,
                        BUSINESS_ID
                )
        ).thenReturn(Optional.of(ingredient));

        when(
                ingredientMapper.toResponse(ingredient)
        ).thenReturn(ingredientResponse);

        IngredientResponse result =
                ingredientCacheService.getIngredientById(
                        BUSINESS_ID,
                        INGREDIENT_ID
                );

        assertEquals(INGREDIENT_ID, result.id());
        assertEquals("Milk", result.name());
    }


    // =====================================================
    // TEST 3: REJECT MISSING INGREDIENT
    // =====================================================

    @Test
    void rejectMissingIngredient() {

        when(
                ingredientRepository.findByIdAndBusinessId(
                        INGREDIENT_ID,
                        BUSINESS_ID
                )
        ).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> ingredientCacheService.getIngredientById(
                        BUSINESS_ID,
                        INGREDIENT_ID
                )
        );

        verifyNoInteractions(ingredientMapper);
    }


    // =====================================================
    // TEST 4: HANDLE EMPTY INGREDIENT LIST
    // =====================================================

    @Test
    void returnEmptyIngredientList() {

        when(
                ingredientRepository
                        .findAllByBusinessIdOrderByNameAsc(
                                BUSINESS_ID
                        )
        ).thenReturn(List.of());

        List<IngredientResponse> result =
                ingredientCacheService.getAllIngredients(
                        BUSINESS_ID
                );

        assertNotNull(result);
        assertTrue(result.isEmpty());

        verifyNoInteractions(ingredientMapper);
    }
}