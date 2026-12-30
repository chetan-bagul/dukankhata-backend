ALTER TABLE dukan_khata.products
 ADD COLUMN inventory_policy varchar(24) NOT NULL DEFAULT 'PRODUCT_STOCK',
 ADD COLUMN estimated_unit_cost numeric(12,2);
UPDATE dukan_khata.products SET inventory_policy='RECIPE_BASED' WHERE tracking_type='BATCH_BASED';
ALTER TABLE dukan_khata.products ADD CHECK (
 (tracking_type='QUANTITY_BASED' AND inventory_policy IN ('PRODUCT_STOCK','NO_TRACKING','RECIPE_BASED')
 OR tracking_type='BATCH_BASED' AND inventory_policy='RECIPE_BASED')
 AND (estimated_unit_cost IS NULL OR inventory_policy='NO_TRACKING' AND estimated_unit_cost>0));
CREATE TABLE dukan_khata.cup_ingredients (
 product_id bigint REFERENCES dukan_khata.products(id),
 ingredient_id bigint REFERENCES dukan_khata.ingredients(id),
 amount numeric(15,3) NOT NULL CHECK(amount>0),
 PRIMARY KEY(product_id,ingredient_id)
);
ALTER TABLE dukan_khata.day_entry_sales
 ALTER COLUMN inventory_item_id DROP NOT NULL,
 ALTER COLUMN stock_movement_id DROP NOT NULL,
 ALTER COLUMN average_unit_cost DROP NOT NULL,
 ALTER COLUMN cogs_paise DROP NOT NULL,
 ADD COLUMN cost_method varchar(24) NOT NULL DEFAULT 'INVENTORY_COST',
 ADD CHECK (
 (cost_method='INVENTORY_COST' AND inventory_item_id IS NOT NULL AND stock_movement_id IS NOT NULL AND average_unit_cost IS NOT NULL AND cogs_paise IS NOT NULL)
 OR (inventory_item_id IS NULL AND stock_movement_id IS NULL AND
 ((cost_method='UNKNOWN' AND average_unit_cost IS NULL AND cogs_paise IS NULL)
 OR (cost_method='ESTIMATED_COST' AND average_unit_cost IS NOT NULL AND cogs_paise IS NOT NULL)
 OR (cost_method='RECIPE_COST' AND cogs_paise IS NOT NULL))));
