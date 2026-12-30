package com.dukanKhataBackend.demo.modules.inventory.service;

import com.dukanKhataBackend.demo.common.exception.ResourceNotFoundException;
import com.dukanKhataBackend.demo.modules.ingredient.entity.Ingredient;
import com.dukanKhataBackend.demo.modules.ingredient.repository.IngredientRepository;
import com.dukanKhataBackend.demo.modules.inventory.entity.InventoryItem;
import com.dukanKhataBackend.demo.modules.inventory.enums.InventoryItemType;
import com.dukanKhataBackend.demo.modules.product.entity.Product;
import com.dukanKhataBackend.demo.modules.product.enums.ProductTrackingType;

import jakarta.persistence.EntityManager;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Resolves the current catalog name and tracking status for inventory items. */
@Component
@RequiredArgsConstructor
public class InventoryItemDetailsResolver {

    private final IngredientRepository ingredientRepository;
    private final EntityManager entityManager;

    public record Details(String name, boolean trackingEnabled, boolean active) {

        public boolean operational() {
            return trackingEnabled && active;
        }
    }

    // Resolve metadata for a whole page using at most two master-data queries.
    public Map<Long, Details> resolve(Long businessId, Collection<InventoryItem> items) {
        List<Long> ingredientIds =
                items.stream()
                        .map(InventoryItem::getIngredientId)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();
        List<Long> productIds =
                items.stream()
                        .map(InventoryItem::getProductId)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();

        Map<Long, Ingredient> ingredients = new HashMap<>();
        if (!ingredientIds.isEmpty()) {
            ingredientRepository
                    .findAllByBusinessIdAndIdIn(businessId, ingredientIds)
                    .forEach(ingredient -> ingredients.put(ingredient.getId(), ingredient));
        }

        Map<Long, Product> products = new HashMap<>();
        if (!productIds.isEmpty()) {
            entityManager
                    .createQuery(
                            """
                    SELECT p FROM Product p
                    WHERE p.businessId = :businessId AND p.id IN :ids
                    """,
                            Product.class)
                    .setParameter("businessId", businessId)
                    .setParameter("ids", productIds)
                    .getResultList()
                    .forEach(product -> products.put(product.getId(), product));
        }

        Map<Long, Details> result = new HashMap<>();
        for (InventoryItem item : items) {
            if (!Objects.equals(businessId, item.getBusinessId())) {
                throw new ResourceNotFoundException("Inventory item not found");
            }
            if (item.getItemType() == InventoryItemType.INGREDIENT) {
                Ingredient ingredient = ingredients.get(item.getIngredientId());
                if (ingredient == null) {
                    throw new ResourceNotFoundException("Inventory ingredient not found");
                }
                result.put(item.getId(), fromIngredient(ingredient));
            } else {
                Product product = products.get(item.getProductId());
                if (product == null) {
                    throw new ResourceNotFoundException("Inventory product not found");
                }
                result.put(item.getId(), fromProduct(product));
            }
        }
        return result;
    }

    public Details fromIngredient(Ingredient ingredient) {
        return new Details(
                ingredient.getName(),
                ingredient.isInventoryTrackingEnabled(),
                ingredient.isActive());
    }

    public Details fromProduct(Product product) {
        String inventoryPolicy = product.getInventoryPolicy();
        boolean tracksFinishedStock =
                product.getTrackingType() == ProductTrackingType.QUANTITY_BASED
                        && (inventoryPolicy == null || "PRODUCT_STOCK".equals(inventoryPolicy));
        return new Details(product.getName(), tracksFinishedStock, product.isActive());
    }
}
