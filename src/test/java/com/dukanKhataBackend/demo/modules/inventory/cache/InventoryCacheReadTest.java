package com.dukanKhataBackend.demo.modules.inventory.cache;

import com.dukanKhataBackend.demo.modules.inventory.dto.request.InventoryFilterRequest;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventoryPageResponse;
import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventorySummaryResponse;
import com.dukanKhataBackend.demo.modules.inventory.enums.InventoryItemType;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InventoryCacheReadTest {
    private final InventoryGeneration generation = mock(InventoryGeneration.class);
    private final InventoryCacheService service = new InventoryCacheService(new ConcurrentMapCacheManager(), generation);
    private final InventorySummaryResponse summary =
            new InventorySummaryResponse(1L, 1, 1, 0, 0, 0, BigDecimal.TEN);

    @Test
    void secondReadUsesCachedSummaryAndOtherBusinessDoesNot() {
        assertSame(summary, service.getInventorySummary(1L, () -> summary));
        assertSame(summary, service.getInventorySummary(1L, () -> fail("Unexpected database read")));
        assertNull(service.getInventorySummary(10L, () -> null));
        assertNotEquals(InventoryCacheKey.item(1L, 2L), InventoryCacheKey.item(10L, 2L));
    }

    @Test
    void nullAndDatabaseExceptionsAreNeverCached() {
        assertNull(service.getInventorySummary(1L, () -> null));
        var failure = new IllegalArgumentException("Database error");
        assertSame(failure, assertThrows(IllegalArgumentException.class,
                () -> service.getInventorySummary(1L, () -> { throw failure; })));
        assertSame(summary, service.getInventorySummary(1L, () -> summary));
    }

    @Test
    void cacheLookupFailureFallsBackToDatabase() {
        var manager = mock(CacheManager.class);
        when(manager.getCache(anyString())).thenThrow(new IllegalStateException("offline"));
        assertSame(summary, new InventoryCacheService(manager, generation).getInventorySummary(1L, () -> summary));
    }

    @Test
    void failedRedisWriteDoesNotLoseDatabaseResponse() {
        var manager = mock(CacheManager.class);
        var cache = mock(Cache.class);
        when(manager.getCache(anyString())).thenReturn(new TransactionAwareCacheDecorator(cache));
        doThrow(new IllegalStateException("offline")).when(cache).put(any(), any());
        assertSame(summary, new InventoryCacheService(manager, generation).getInventorySummary(1L, () -> summary));
        verify(cache).put("business:1:g:0", summary);
    }

    @Test
    void listAndLowStockPagesHaveDifferentRegions() {
        var filter = new InventoryFilterRequest(null, true, false, 0, 10, "id", "ASC");
        var page = service.getInventoryList(1L, filter, () ->
                new InventoryPageResponse<>(List.of(), 0, 10, 0, 0, true, true, false, false));
        assertSame(page, service.getInventoryList(1L, filter, () -> fail("Missing page")));
        assertNull(service.getLowStockItems(1L, filter, () -> null));
    }

    @Test
    void everyFilterFieldContributesToThePageKey() {
        var defaults = new InventoryFilterRequest(null, null, null, null, null, null, null);
        var variants = List.of(defaults,
                new InventoryFilterRequest(InventoryItemType.PRODUCT, false, false, 0, 10, "id", "ASC"),
                new InventoryFilterRequest(null, true, false, 0, 10, "id", "ASC"),
                new InventoryFilterRequest(null, false, true, 0, 10, "id", "ASC"),
                new InventoryFilterRequest(null, false, false, 1, 10, "id", "ASC"),
                new InventoryFilterRequest(null, false, false, 0, 20, "id", "ASC"),
                new InventoryFilterRequest(null, false, false, 0, 10, "createdAt", "ASC"),
                new InventoryFilterRequest(null, false, false, 0, 10, "id", "DESC"));
        assertEquals(variants.size(), variants.stream()
                .map(filter -> InventoryCacheKey.list(1L, filter)).distinct().count());
    }
}
