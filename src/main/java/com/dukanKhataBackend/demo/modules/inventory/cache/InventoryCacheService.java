package com.dukanKhataBackend.demo.modules.inventory.cache;

import com.dukanKhataBackend.demo.modules.inventory.dto.request.InventoryFilterRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryItemResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryPageResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventorySummaryResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.cache.Cache;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.function.Supplier;


@Service
@Slf4j
@RequiredArgsConstructor
public class InventoryCacheService {

    private final CacheManager cacheManager;


    // ==================================================
    // 1. GET INVENTORY ITEM
    // ==================================================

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
                key,
                InventoryItemResponse.class,
                loader
        );
    }


    // ==================================================
    // 2. GET INVENTORY SUMMARY
    // ==================================================

    public InventorySummaryResponse getInventorySummary(
            Long businessId,
            Supplier<InventorySummaryResponse> loader
    ) {

        String key =
                InventoryCacheKey.summary(businessId);

        return getOrLoad(
                InventoryCacheNames.INVENTORY_SUMMARY,
                key,
                InventorySummaryResponse.class,
                loader
        );
    }


    // ==================================================
    // 3. GET PAGINATED INVENTORY
    // ==================================================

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
                key,
                loader
        );
    }


    // ==================================================
    // 4. GET LOW-STOCK INVENTORY
    // ==================================================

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
                key,
                loader
        );
    }


    // ==================================================
    // 5. GENERIC CACHE-ASIDE OPERATION
    // ==================================================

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

// ==================================================
// 6. HANDLE PAGINATED RESPONSE TYPE
// ==================================================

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

    /** Invalidate only after the enclosing database transaction commits. */
    public void evictInventoryCaches(Long businessId) {
        java.util.Objects.requireNonNull(businessId, "Business ID is required");
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Inventory invalidation requires an active synchronized transaction");
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        invalidateInventoryCaches(businessId);
                    }
                });
    }

    private Cache immediate(Cache cache) {
        if (cache instanceof TransactionAwareCacheDecorator decorator) {
            return decorator.getTargetCache();
        }
        return cache;
    }

    private void invalidateInventoryCaches(Long businessId) {
        // A delimiter after the business ID prevents business 1 matching business 10.
        // No authentication/session, ingredient or recipe cache is cleared here.
        for (String name : java.util.List.of(
                InventoryCacheNames.INVENTORY_ITEM,
                InventoryCacheNames.INVENTORY_SUMMARY,
                InventoryCacheNames.INVENTORY_LIST,
                InventoryCacheNames.INVENTORY_LOW_STOCK)) {
            try {
                Cache cache = cacheManager.getCache(name);
                if (cache != null) {
                    Cache target = immediate(cache);
                    if (target instanceof RedisCache redis) {
                        String scope = InventoryCacheKey.business(businessId);
                        if (InventoryCacheNames.INVENTORY_SUMMARY.equals(name)) {
                            redis.evict(scope);
                        } else {
                            redis.clear(scope + ":*");
                        }
                    } else {
                        // Fallback for cache providers without pattern support.
                        target.invalidate();
                    }
                }
            } catch (RuntimeException exception) {
                log.warn("Inventory cache invalidation failed: cache={}, business={}",
                        name, businessId, exception);
            }
        }
    }
}