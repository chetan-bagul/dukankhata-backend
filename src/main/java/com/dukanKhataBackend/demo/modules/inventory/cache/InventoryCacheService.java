package com.dukanKhataBackend.demo.modules.inventory.cache;

import com.dukanKhataBackend.demo.modules.inventory.dto.request.InventoryFilterRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryItemResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryPageResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventorySummaryResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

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

                cache.put(key, response);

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
}