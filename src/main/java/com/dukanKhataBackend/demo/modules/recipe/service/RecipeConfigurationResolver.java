package com.dukanKhataBackend.demo.modules.recipe.service;

import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.modules.ingredient.dto.request.CreateIngredientPackageRequest;
import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.entity.IngredientPackage;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientPackageRepository;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;
import com.dukanKhataBackend.demo.modules.ingredient.service.IngredientPackageService;
import com.dukanKhataBackend.demo.modules.ingredient.service.IngredientService;
import com.dukanKhataBackend.demo.modules.recipe.dto.request.*;
import com.dukanKhataBackend.demo.modules.recipe.enums.MeasurementUnit;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Resolves ingredients and packages for a recipe within the caller's transaction. */
@Service
@RequiredArgsConstructor
public class RecipeConfigurationResolver {
    private final IngredientRepository ingredients;
    private final IngredientPackageRepository packages;
    private final IngredientService ingredientService;
    private final IngredientPackageService packageService;

    // Caller must hold the active business lock in the outer transaction.
    @Transactional(propagation = Propagation.MANDATORY)
    public CreateRecipeRequest resolve(Long businessId, RecipeConfigurationRequest request) {
        List<RecipeIngredientRequest> lines = new ArrayList<>();
        Set<Long> ingredientIds = new HashSet<>();
        for (var line : request.ingredients()) {
            Ingredient ingredient = resolveIngredient(businessId, line);
            if (!ingredientIds.add(ingredient.getId())) {
                throw new BusinessException("Duplicate ingredient in recipe");
            }
            Long packageId =
                    line.measurementUnit() == MeasurementUnit.PACKAGE
                            ? resolvePackage(businessId, ingredient, line)
                            : null;
            lines.add(
                    new RecipeIngredientRequest(
                            ingredient.getId(),
                            packageId,
                            line.quantity(),
                            line.measurementUnit()));
        }
        return new CreateRecipeRequest(
                request.batchUnit(),
                request.outputMode(),
                request.lossMode(),
                request.estimatedInputVolumeMl(),
                request.lossVolumeMl(),
                request.lossPercentage(),
                request.manualOutputVolumeMl(),
                request.servingSizeMl(),
                request.servingsPerBatch(),
                request.batchCalculationMode(),
                lines);
    }

    private Ingredient resolveIngredient(
            Long businessId, RecipeIngredientConfigurationRequest line) {
        Long id = line.ingredientId();
        if (id == null) {
            var input = line.newIngredient();
            // Reuse only an active ingredient with matching name and base unit.
            var existing =
                    ingredients.findAllByBusinessIdOrderByNameAsc(businessId).stream()
                            .filter(i -> i.getName().strip().equalsIgnoreCase(input.name().strip()))
                            .findFirst();
            if (existing.isPresent()) {
                Ingredient item = existing.get();
                if (!item.isActive() || item.getBaseUnit() != input.baseUnit()) {
                    throw new BusinessException(
                            "Existing ingredient is archived or has a different base unit");
                }
                return item;
            }
            id = ingredientService.createIngredient(businessId, input).id();
        }
        return ingredients
                .findByIdAndBusinessIdAndActiveTrue(id, businessId)
                .orElseThrow(
                        () ->
                                new BusinessException(
                                        "Active ingredient not found in this business"));
    }

    private Long resolvePackage(
            Long businessId, Ingredient ingredient, RecipeIngredientConfigurationRequest line) {
        var packageQuantity = line.quantityPerPackage();
        var ingredientPackages =
                packages.findAllByBusinessIdAndIngredientIdOrderByPackageNameAsc(
                        businessId, ingredient.getId());
        var matchingPackage =
                ingredientPackages.stream()
                        .filter(IngredientPackage::isActive)
                        .filter(p -> p.getBaseUnit() == ingredient.getBaseUnit())
                        .filter(p -> p.getQuantityPerPackage().compareTo(packageQuantity) == 0)
                        .findFirst();
        if (matchingPackage.isPresent()) {
            return matchingPackage.get().getId();
        }
        String unit =
                switch (ingredient.getBaseUnit()) {
                    case GRAM -> "g";
                    case ML -> "ml";
                    case PIECE -> "piece";
                };
        String prefix =
                packageQuantity.stripTrailingZeros().toPlainString() + " " + unit + " Packet";
        String name = prefix;
        int suffix = 2;
        // Never restore or overwrite an archived package or a conflicting name.
        while (packages.existsByBusinessIdAndIngredientIdAndNormalizedPackageName(
                businessId, ingredient.getId(), name)) {
            name = prefix + " (" + suffix++ + ")";
        }
        return packageService
                .createPackage(
                        businessId,
                        ingredient.getId(),
                        new CreateIngredientPackageRequest(name, packageQuantity))
                .id();
    }
}
