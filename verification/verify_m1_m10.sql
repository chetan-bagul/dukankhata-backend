-- Read-only checks for the Day Entry schema and the resulting daily records.
SELECT installed_rank, version, description, success
FROM dukan_khata.flyway_schema_history
ORDER BY installed_rank;

SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'dukan_khata'
    AND table_name IN ('day_entries', 'day_entry_production', 'day_entry_sales')
ORDER BY table_name;

-- Replace business ID 1 with the business you are verifying.
SELECT business_id, business_date, revision, status,
       reported_sales_paise / 100.0 AS reported_sales_rs,
       collection_paise / 100.0 AS collections_rs,
       known_cogs_paise / 100.0 AS known_cogs_rs,
       cogs_paise / 100.0 AS complete_cogs_rs
FROM dukan_khata.day_entries
WHERE business_id = 1
ORDER BY business_date DESC, revision DESC;

SELECT s.day_entry_id, s.product_name, s.quantity, s.revenue_paise / 100.0 AS sales_rs,
       s.average_unit_cost, s.cogs_paise / 100.0 AS cogs_rs, s.stock_movement_id
FROM dukan_khata.day_entry_sales s
JOIN dukan_khata.day_entries d
    ON d.business_id = s.business_id AND d.id = s.day_entry_id
WHERE d.business_id = 1 AND d.status = 'ACTIVE'
ORDER BY d.business_date DESC;

SELECT p.day_entry_id, p.production_batch_id, p.actual_sold_servings,
       p.sold_servings_cost_paise / 100.0 AS serving_cogs_rs
FROM dukan_khata.day_entry_production p
WHERE p.business_id = 1
ORDER BY p.day_entry_id DESC;

-- Any returned row identifies a duplicate daily revision.
SELECT business_id, business_date, revision, count(*)
FROM dukan_khata.day_entries
GROUP BY business_id, business_date, revision
HAVING count(*) > 1;

-- Any returned row identifies a production batch linked more than once.
SELECT business_id, production_batch_id, count(*)
FROM dukan_khata.day_entry_production
GROUP BY business_id, production_batch_id
HAVING count(*) > 1;

-- Any returned row identifies a purchase with multiple linked expenses.
SELECT business_id, purchase_id, count(*)
FROM dukan_khata.expenses
WHERE purchase_id IS NOT NULL
GROUP BY business_id, purchase_id
HAVING count(*) > 1;
