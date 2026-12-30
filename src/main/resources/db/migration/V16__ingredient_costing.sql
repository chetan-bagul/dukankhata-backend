-- NULL method preserves the existing behaviour when tracking changes.
ALTER TABLE dukan_khata.ingredients
  ADD COLUMN costing_method varchar(12),
  ADD COLUMN manual_unit_cost numeric(12,2),
  ADD COLUMN costing_revision bigint NOT NULL DEFAULT 0,
  ADD CONSTRAINT ingredient_cost_policy CHECK (
    CASE WHEN costing_method='MANUAL' THEN manual_unit_cost IS NOT NULL
          AND manual_unit_cost>0 AND manual_unit_cost<'Infinity'::numeric
    ELSE manual_unit_cost IS NULL AND (costing_method IS NULL OR costing_method IN ('AVERAGE','ZERO','UNKNOWN')) END
  );

-- V9 columns retain their original stock movement meaning for reversals.
-- NULL method identifies legacy rows. Never derive legacy values from current prices.
ALTER TABLE dukan_khata.production_batch_ingredients
  ADD COLUMN costing_method varchar(12),
  ADD COLUMN recipe_rate_snapshot numeric(20,8),
  ADD COLUMN recipe_cost_paise bigint,
  ADD CONSTRAINT production_cost_policy CHECK (
    CASE WHEN costing_method IS NULL OR costing_method='UNKNOWN'
      THEN recipe_rate_snapshot IS NULL AND recipe_cost_paise IS NULL
    ELSE costing_method IN ('AVERAGE','MANUAL','ZERO')
      AND recipe_rate_snapshot IS NOT NULL AND recipe_rate_snapshot>=0
      AND recipe_cost_paise IS NOT NULL AND recipe_cost_paise>=0 END
  );
