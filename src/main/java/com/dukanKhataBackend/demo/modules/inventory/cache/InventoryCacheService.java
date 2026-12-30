package com.dukanKhataBackend.demo.modules.inventory.cache;

import com.dukanKhataBackend.demo.modules.inventory.dto.request.InventoryFilterRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryItemResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryPageResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventorySummaryResponse;

import org.springframework.beans.factory.annotation.Autowired;
import lombok.extern.slf4j.Slf4j;

import org.springframework.cache.Cache;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.function.Supplier;

@Service
@Slf4j
public class InventoryCacheService {

    private final CacheManager cacheManager;
    private final InventoryGeneration generation;

    @Autowired
    public InventoryCacheService(CacheManager cacheManager, InventoryGeneration generation) {
        this.cacheManager = cacheManager;
        this.generation = generation;
    }

    private String scoped(Long businessId, String key) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && !TransactionSynchronizationManager.isCurrentTransactionReadOnly()) return key;
        return key + ":g:" + generation.current(businessId);
    }

    // Get inventory item

    public InventoryItemResponse getInventoryItem(
            Long businessId,
            Long inventoryItemId,
            Supplier<InventoryItemResponse> loader
    ) {

        String key = InventoryCacheKey.item(
                businessId,
                inventoryItemId
        );

        return getOrLoad(
                InventoryCacheNames.INVENTORY_ITEM,
                scoped(businessId, key),
                InventoryItemResponse.class,
                loader
        );
    }

    // Get inventory summary

    public InventorySummaryResponse getInventorySummary(
            Long businessId,
            Supplier<InventorySummaryResponse> loader
    ) {

        String key =
                InventoryCacheKey.summary(businessId);

        return getOrLoad(
                InventoryCacheNames.INVENTORY_SUMMARY,
                scoped(businessId, key),
                InventorySummaryResponse.class,
                loader
        );
    }

    // Get paginated inventory

    public InventoryPageResponse<InventoryItemResponse>
    getInventoryList(

            Long businessId,

            InventoryFilterRequest filter,

            Supplier<InventoryPageResponse<
                    InventoryItemResponse>> loader

    ) {

        String key =
                InventoryCacheKey.list(
                        businessId,
                        filter
                );

        return getPage(
                InventoryCacheNames.INVENTORY_LIST,
                scoped(businessId, key),
                loader
        );
    }

    // Get low-stock inventory

    public InventoryPageResponse<InventoryItemResponse>
    getLowStockItems(

            Long businessId,

            InventoryFilterRequest filter,

            Supplier<InventoryPageResponse<
                    InventoryItemResponse>> loader

    ) {

        String key =
                InventoryCacheKey.list(
                        businessId,
                        filter
                );

        return getPage(
                InventoryCacheNames.INVENTORY_LOW_STOCK,
                scoped(businessId, key),
                loader
        );
    }

    // Generic cache-aside operation

    private <T> T getOrLoad(

            String cacheName,

            String key,

            Class<T> responseType,

            Supplier<T> loader

    ) {

        // A write transaction must see its own changes and never publish uncommitted data.
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && !TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            return loader.get();
        }

        Cache cache = null;

        try {

            cache = cacheManager.getCache(cacheName);

            if (cache != null) {

                T cachedValue =
                        cache.get(key, responseType);

                if (cachedValue != null) {

                    log.debug(
                            "Inventory cache HIT: {}",
                            cacheName
                    );

                    return cachedValue;
                }
            }

        } catch (RuntimeException exception) {
            cache = null;
            log.warn(
                    "Inventory cache read failed: {}",
                    cacheName
            );
        }

        log.debug(
                "Inventory cache MISS: {}",
                cacheName
        );

        // Load the actual database response.
        // Database exceptions must not be swallowed.

        T response = loader.get();

        // Store only non-null responses.

        if (cache != null && response != null) {

            try {

                // Keep Redis failures inside this try block instead of a deferred callback.
                immediate(cache).put(key, response);

            } catch (RuntimeException exception) {

                log.warn(
                        "Inventory cache write failed: {}",
                        cacheName
                );
            }
        }

        return response;
    }

// Handle paginated response type

    @SuppressWarnings("unchecked")
    private InventoryPageResponse<InventoryItemResponse> getPage(

            String cacheName,

            String key,

            Supplier<InventoryPageResponse<
                    InventoryItemResponse>> loader

    ) {

        Class<InventoryPageResponse<InventoryItemResponse>>
                responseType =

                (Class<InventoryPageResponse<InventoryItemResponse>>)
                        (Class<?>) InventoryPageResponse.class;

        return getOrLoad(
                cacheName,
                key,
                responseType,
                loader
        );
    }

    /** The new version becomes visible only when the enclosing transaction commits. */
    public void evictInventoryCaches(Long businessId) {
        java.util.Objects.requireNonNull(businessId, "Business ID is required");
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Inventory invalidation requires an active synchronized transaction");
        }

        // Old versions expire by TTL. A late fill only populates the old generation.
        generation.advance(businessId);
    }

    private Cache immediate(Cache cache) {
        if (cache instanceof TransactionAwareCacheDecorator decorator) {
            return decorator.getTargetCache();
        }
        return cache;
    }

}
