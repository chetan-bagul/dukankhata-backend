package com.dukanKhataBackend.demo.modules.inventory.cache;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class InventoryCacheInvalidationTest {
    private final CacheManager manager = mock(CacheManager.class);
    private final Cache item = mock(Cache.class);
    private final Cache summary = mock(Cache.class);
    private final Cache list = mock(Cache.class);
    private final Cache lowStock = mock(Cache.class);
    private final InventoryCacheService service = new InventoryCacheService(manager);

    @BeforeEach
    void beginTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void cleanup() {
        TransactionSynchronizationManager.clear();
    }

    private void configureCaches() {
        when(manager.getCache(InventoryCacheNames.INVENTORY_ITEM)).thenReturn(item);
        when(manager.getCache(InventoryCacheNames.INVENTORY_SUMMARY)).thenReturn(summary);
        when(manager.getCache(InventoryCacheNames.INVENTORY_LIST)).thenReturn(list);
        when(manager.getCache(InventoryCacheNames.INVENTORY_LOW_STOCK)).thenReturn(lowStock);
    }

    private void commit() {
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(TransactionSynchronization::afterCommit);
    }

    @Test
    void invalidatesAllInventoryRegionsOnlyAfterCommit() {
        configureCaches();
        service.evictInventoryCaches(1L);
        verifyNoInteractions(manager, item, summary, list, lowStock);
        commit();
        verify(item).invalidate();
        verify(summary).invalidate();
        verify(list).invalidate();
        verify(lowStock).invalidate();
        verify(manager).getCache(InventoryCacheNames.INVENTORY_ITEM);
        verify(manager).getCache(InventoryCacheNames.INVENTORY_SUMMARY);
        verify(manager).getCache(InventoryCacheNames.INVENTORY_LIST);
        verify(manager).getCache(InventoryCacheNames.INVENTORY_LOW_STOCK);
        verifyNoMoreInteractions(manager);
    }

    @Test
    void rollbackDoesNotInvalidate() {
        service.evictInventoryCaches(1L);
        TransactionSynchronizationManager.getSynchronizations().forEach(
                callback -> callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verifyNoInteractions(manager, item, summary, list, lowStock);
    }

    @Test
    void failureInOneRegionDoesNotPreventRemainingInvalidations() {
        configureCaches();
        when(item.invalidate()).thenThrow(new IllegalStateException("Redis unavailable"));
        service.evictInventoryCaches(1L);
        commit();
        verify(summary).invalidate();
        verify(list).invalidate();
        verify(lowStock).invalidate();
    }

    @Test
    void rejectsInvalidationWithoutTransaction() {
        TransactionSynchronizationManager.clear();
        assertThrows(IllegalStateException.class, () -> service.evictInventoryCaches(1L));
        verifyNoInteractions(manager);
    }
}
