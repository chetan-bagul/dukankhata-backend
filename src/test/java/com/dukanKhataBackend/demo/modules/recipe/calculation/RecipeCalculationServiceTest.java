package com.dukanKhataBackend.demo.modules.recipe.calculation;

import com.dukanKhataBackend.demo.common.exception.BusinessException;

import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;
import com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit;

import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;

import com.dukanKhataBackend.demo.modules.recipe.dto.request.CreateRecipeRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.RecipeIngredientRequest;
import com.dukanKhataBackend.demo.modules.recipe.dto.response.RecipePreviewResponse;

import com.dukanKhataBackend.demo.modules.recipe.enums.BatchCalculationMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.MeasurementUnit;
import com.dukanKhataBackend.demo.modules.recipe.enums.ProductionLossMode;
import com.dukanKhataBackend.demo.modules.recipe.enums.RecipeOutputMode;

import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeIngredientMapper;
import com.dukanKhataBackend.demo.modules.recipe.mapper.RecipeMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RecipeCalculationServiceTest {

    private MeasurementConversionService conversionService;

    private RecipeCalculationService calculationService;

    private Product product;

    private Ingredient milk;

    private Ingredient water;

    private Ingredient teaPowder;

    private IngredientPackage teaPacket;

    @BeforeEach
    void setUp() {

        conversionService =
                new MeasurementConversionService();

        RecipeIngredientMapper ingredientMapper =
                new RecipeIngredientMapper();

        RecipeMapper recipeMapper =
                new RecipeMapper(ingredientMapper);

        calculationService =
                new RecipeCalculationService(
                        conversionService,
                        ingredientMapper,
                        recipeMapper
                );

        product = Product.builder()
                .id(1L)
                .businessId(1L)
                .name("Regular Tea")
                .trackingType(
                        ProductTrackingType.BATCH_BASED
                )
                .sellingUnit("Glass")
                .sellingPrice(decimal("12.00"))
                .active(true)
                .build();

        milk = Ingredient.builder()
                .id(1L)
                .businessId(1L)
                .name("Milk")
                .baseUnit(BaseUnit.ML)
                .active(true)
                .build();

        water = Ingredient.builder()
                .id(2L)
                .businessId(1L)
                .name("Water")
                .baseUnit(BaseUnit.ML)
                .active(true)
                .build();

        teaPowder = Ingredient.builder()
                .id(3L)
                .businessId(1L)
                .name("Tea Powder")
                .baseUnit(BaseUnit.GRAM)
                .active(true)
                .build();

        teaPacket = IngredientPackage.builder()
                .id(1L)
                .businessId(1L)
                .ingredientId(3L)
                .packageName("Small Packet")
                .quantityPerPackage(decimal("50"))
                .baseUnit(BaseUnit.GRAM)
                .active(true)
                .build();
    }

    @Test
    void shouldConvertLitresToMillilitres() {

        RecipeIngredientRequest request =
                new RecipeIngredientRequest(
                        1L,
                        null,
                        decimal("2"),
                        MeasurementUnit.LITRE
                );

        var result = conversionService.convert(
                request,
                milk,
                null
        );

        assertEquals(BaseUnit.ML, result.baseUnit());

        assertDecimal(
                "1000",
                result.conversionFactor()
        );

        assertDecimal(
                "2000",
                result.normalizedQuantity()
        );
    }

    @Test
    void shouldConvertPackageToGrams() {

        RecipeIngredientRequest request =
                new RecipeIngredientRequest(
                        3L,
                        1L,
                        decimal("2"),
                        MeasurementUnit.PACKAGE
                );

        var result = conversionService.convert(
                request,
                teaPowder,
                teaPacket
        );

        assertDecimal(
                "100",
                result.normalizedQuantity()
        );
    }

    @Test
    void shouldRejectIncompatibleMeasurement() {

        RecipeIngredientRequest request =
                new RecipeIngredientRequest(
                        1L,
                        null,
                        decimal("2"),
                        MeasurementUnit.KILOGRAM
                );

        assertThrows(
                BusinessException.class,
                () -> conversionService.convert(
                        request,
                        milk,
                        null
                )
        );
    }

    @Test
    void shouldRejectPackageFromAnotherIngredient() {

        RecipeIngredientRequest request =
                new RecipeIngredientRequest(
                        1L,
                        1L,
                        decimal("1"),
                        MeasurementUnit.PACKAGE
                );

        assertThrows(
                BusinessException.class,
                () -> conversionService.convert(
                        request,
                        milk,
                        teaPacket
                )
        );
    }

    @Test
    void shouldCalculateCombinedVolume() {

        CreateRecipeRequest request =
                createVolumeRecipe(
                        BatchCalculationMode.COMBINED_VOLUME,
                        decimal("6"),
                        defaultIngredients()
                );

        RecipePreviewResponse result =
                calculate(request, 3);

        assertDecimal(
                "6750",
                result.estimatedInputVolumePerBatchMl()
        );

        assertDecimal(
                "405",
                result.productionLossPerBatchMl()
        );

        assertDecimal(
                "6345",
                result.usableOutputPerBatchMl()
        );

        assertEquals(
                97,
                result.servingsPerBatch().intValue()
        );

        assertEquals(
                292L,
                result.totalServings().longValue()
        );

        assertDecimal(
                "55",
                result.totalRemainingVolumeMl()
        );

        assertDecimal(
                "3504",
                result.totalEstimatedRevenue()
        );

        assertDecimal(
                "13500",
                result.totalIngredientRequirements()
                        .get(0)
                        .normalizedQuantity()
        );
    }

    @Test
    void shouldCalculateIndividualBatches() {

        CreateRecipeRequest request =
                createVolumeRecipe(
                        BatchCalculationMode.INDIVIDUAL_BATCH,
                        decimal("6"),
                        defaultIngredients()
                );

        RecipePreviewResponse result =
                calculate(request, 3);

        assertEquals(
                291L,
                result.totalServings().longValue()
        );

        assertDecimal(
                "120",
                result.totalRemainingVolumeMl()
        );

        assertDecimal(
                "3492",
                result.totalEstimatedRevenue()
        );
    }

    @Test
    void shouldRejectInvalidLossPercentage() {

        CreateRecipeRequest request =
                createVolumeRecipe(
                        BatchCalculationMode.COMBINED_VOLUME,
                        decimal("100"),
                        defaultIngredients()
                );

        assertThrows(
                BusinessException.class,
                () -> calculate(request, 3)
        );
    }

    @Test
    void shouldRejectDuplicateIngredients() {

        List<RecipeIngredientRequest> ingredients =
                List.of(
                        new RecipeIngredientRequest(
                                1L,
                                null,
                                decimal("4.5"),
                                MeasurementUnit.LITRE
                        ),
                        new RecipeIngredientRequest(
                                1L,
                                null,
                                decimal("2.25"),
                                MeasurementUnit.LITRE
                        )
                );

        CreateRecipeRequest request =
                createVolumeRecipe(
                        BatchCalculationMode.COMBINED_VOLUME,
                        decimal("6"),
                        ingredients
                );

        assertThrows(
                BusinessException.class,
                () -> calculate(request, 3)
        );
    }

    @Test
    void shouldCalculateFixedYieldRecipe() {

        CreateRecipeRequest request =
                new CreateRecipeRequest(
                        "Cup",
                        RecipeOutputMode.FIXED_YIELD,
                        ProductionLossMode.NONE,

                        null,
                        null,
                        null,
                        null,
                        null,

                        1,
                        null,

                        List.of(
                                new RecipeIngredientRequest(
                                        1L,
                                        null,
                                        decimal("100"),
                                        MeasurementUnit.ML
                                )
                        )
                );

        RecipePreviewResponse result =
                calculate(request, 5);

        assertEquals(
                5L,
                result.totalServings().longValue()
        );

        assertDecimal(
                "60",
                result.totalEstimatedRevenue()
        );

        assertNull(
                result.totalUsableOutputMl()
        );

        assertDecimal(
                "500",
                result.totalIngredientRequirements()
                        .get(0)
                        .normalizedQuantity()
        );
    }

    @Test
    void shouldRejectInvalidBatchCount() {

        CreateRecipeRequest request =
                createVolumeRecipe(
                        BatchCalculationMode.COMBINED_VOLUME,
                        decimal("6"),
                        defaultIngredients()
                );

        assertThrows(
                BusinessException.class,
                () -> calculate(request, 0)
        );
    }

    @Test
    void shouldRejectIngredientFromAnotherBusiness() {

        Ingredient otherBusinessMilk =
                Ingredient.builder()
                        .id(1L)
                        .businessId(2L)
                        .name("Other Business Milk")
                        .baseUnit(BaseUnit.ML)
                        .active(true)
                        .build();

        CreateRecipeRequest request =
                createVolumeRecipe(
                        BatchCalculationMode.COMBINED_VOLUME,
                        decimal("6"),
                        defaultIngredients()
                );

        assertThrows(
                BusinessException.class,
                () -> calculationService.calculate(
                        product,
                        request,
                        3,
                        Map.of(
                                1L, otherBusinessMilk,
                                2L, water,
                                3L, teaPowder
                        ),
                        Map.of(1L, teaPacket)
                )
        );
    }

    @Test
    void shouldRejectIncorrectInputVolume() {

        CreateRecipeRequest request =
                new CreateRecipeRequest(
                        "Jar",
                        RecipeOutputMode.VOLUME_BASED,
                        ProductionLossMode.NONE,

                        decimal("9000"),
                        null,
                        null,
                        null,
                        decimal("65"),

                        null,
                        BatchCalculationMode.COMBINED_VOLUME,

                        defaultIngredients()
                );

        assertThrows(
                BusinessException.class,
                () -> calculate(request, 1)
        );
    }

    // Helper methods used by test cases

    private RecipePreviewResponse calculate(
            CreateRecipeRequest request,
            int batchCount
    ) {

        return calculationService.calculate(
                product,
                request,
                batchCount,
                Map.of(
                        1L, milk,
                        2L, water,
                        3L, teaPowder
                ),
                Map.of(1L, teaPacket)
        ).preview();
    }

    private CreateRecipeRequest createVolumeRecipe(
            BatchCalculationMode calculationMode,
            BigDecimal lossPercentage,
            List<RecipeIngredientRequest> ingredients
    ) {

        return new CreateRecipeRequest(
                "Jar",
                RecipeOutputMode.VOLUME_BASED,
                ProductionLossMode.PERCENTAGE,

                decimal("6750"),
                null,
                lossPercentage,
                null,
                decimal("65"),

                null,
                calculationMode,

                ingredients
        );
    }

    private List<RecipeIngredientRequest> defaultIngredients() {

        return List.of(
                new RecipeIngredientRequest(
                        1L,
                        null,
                        decimal("4.5"),
                        MeasurementUnit.LITRE
                ),

                new RecipeIngredientRequest(
                        2L,
                        null,
                        decimal("2.25"),
                        MeasurementUnit.LITRE
                ),

                new RecipeIngredientRequest(
                        3L,
                        1L,
                        decimal("1"),
                        MeasurementUnit.PACKAGE
                )
        );
    }

    private static BigDecimal decimal(
            String value
    ) {

        return new BigDecimal(value);
    }

    private static void assertDecimal(
            String expected,
            BigDecimal actual
    ) {

        assertNotNull(actual);

        assertEquals(
                0,
                new BigDecimal(expected)
                        .compareTo(actual)
        );
    }
}
