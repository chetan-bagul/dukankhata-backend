-- Existing sessions were created before password rotation support and start at zero.
ALTER TABLE dukan_khata.users ADD COLUMN credential_version BIGINT NOT NULL DEFAULT 0
  CHECK (credential_version >= 0);

-- Initialise categories in the same transaction as the shop, including imports.
CREATE FUNCTION dukan_khata.initialize_shop_categories() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
INSERT INTO dukan_khata.expense_categories
    (business_id, code, name, category_type, system_defined)
SELECT NEW.id, c.code, c.name, c.category_type, TRUE
FROM (VALUES
    ('INVENTORY_PURCHASE', 'Inventory Purchase', 'INVENTORY_PURCHASE'),
    ('RAW_MATERIALS', 'Raw Materials / Supplies', 'UNCLASSIFIED_COST'),
    ('RESALE_GOODS', 'Resale Goods', 'UNCLASSIFIED_COST'),
    ('RENT', 'Rent', 'OPERATING_EXPENSE'),
    ('UTILITIES', 'Utilities', 'OPERATING_EXPENSE'),
    ('SALARY', 'Employee Salary', 'OPERATING_EXPENSE'),
    ('TRANSPORT', 'Transportation', 'OPERATING_EXPENSE'),
    ('MAINTENANCE', 'Maintenance', 'OPERATING_EXPENSE'),
    ('OTHER', 'Other Expenses', 'OPERATING_EXPENSE')
) AS c(code, name, category_type)
ON CONFLICT (business_id,code) DO NOTHING;
RETURN NEW;
END;
$$;

CREATE TRIGGER initialize_shop_categories
AFTER INSERT ON dukan_khata.businesses
FOR EACH ROW EXECUTE FUNCTION dukan_khata.initialize_shop_categories();

-- Preserve existing IDs, custom names, archived rows and historical references.
INSERT INTO dukan_khata.expense_categories
    (business_id, code, name, category_type, system_defined)
SELECT b.id, c.code, c.name, c.category_type, TRUE
FROM dukan_khata.businesses b
CROSS JOIN (VALUES
    ('INVENTORY_PURCHASE', 'Inventory Purchase', 'INVENTORY_PURCHASE'),
    ('RAW_MATERIALS', 'Raw Materials / Supplies', 'UNCLASSIFIED_COST'),
    ('RESALE_GOODS', 'Resale Goods', 'UNCLASSIFIED_COST'),
    ('RENT', 'Rent', 'OPERATING_EXPENSE'),
    ('UTILITIES', 'Utilities', 'OPERATING_EXPENSE'),
    ('SALARY', 'Employee Salary', 'OPERATING_EXPENSE'),
    ('TRANSPORT', 'Transportation', 'OPERATING_EXPENSE'),
    ('MAINTENANCE', 'Maintenance', 'OPERATING_EXPENSE'),
    ('OTHER', 'Other Expenses', 'OPERATING_EXPENSE')
) AS c(code, name, category_type)
ON CONFLICT (business_id,code) DO NOTHING;
