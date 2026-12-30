package com.dukanKhataBackend.demo.modules.inventory.cache;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** A stock change and its cache generation commit or roll back together. */
@Component
public class InventoryGeneration {
    private final JdbcTemplate db;
    public InventoryGeneration(JdbcTemplate db) { this.db = db; }

    public long current(long businessId) {
        return db.queryForObject("""
                SELECT coalesce((SELECT generation FROM dukan_khata.inventory_cache_generation
                                 WHERE business_id=?), 0)
                """, Long.class, businessId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void advance(long businessId) {
        db.update("""
                INSERT INTO dukan_khata.inventory_cache_generation AS g (business_id,generation)
                VALUES (?,1) ON CONFLICT (business_id) DO UPDATE SET generation=g.generation+1
                """, businessId);
    }
}
