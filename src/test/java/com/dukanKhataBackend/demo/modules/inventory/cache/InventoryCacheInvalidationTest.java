package com.dukanKhataBackend.demo.modules.inventory.cache;

import com.dukanKhataBackend.demo.modules.inventory.dto.response.InventorySummaryResponse;
import java.math.BigDecimal;
import org.junit.jupiter.api.*;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InventoryCacheInvalidationTest {
    private final InventoryGeneration generation = mock(InventoryGeneration.class);
    private final InventoryCacheService service =
            new InventoryCacheService(new ConcurrentMapCacheManager(),generation);

    @AfterEach void clear() { TransactionSynchronizationManager.clear(); }

    @Test void rejectsInvalidationWithoutTransaction() {
        assertThrows(IllegalStateException.class, () -> service.evictInventoryCaches(1L));
        verifyNoInteractions(generation);
    }

    @Test void changesVersionInsideWriteTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        service.evictInventoryCaches(1L);
        verify(generation).advance(1L);
        verifyNoMoreInteractions(generation);
    }

    @Test void aLateLoaderCannotRefillTheCommittedGeneration() {
        var before = new InventorySummaryResponse(1L,1,1,0,0,0,BigDecimal.ONE);
        var after = new InventorySummaryResponse(1L,1,1,0,0,0,BigDecimal.TEN);
        when(generation.current(1L)).thenReturn(7L,8L,8L);
        service.getInventorySummary(1L, () -> {
            assertSame(after, service.getInventorySummary(1L, () -> after));
            return before;
        });
        assertSame(after, service.getInventorySummary(1L, () -> fail("Missing fresh summary")));
    }
}
