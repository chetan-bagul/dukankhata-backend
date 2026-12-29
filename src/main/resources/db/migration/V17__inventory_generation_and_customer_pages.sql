-- Updated in the same transaction as stock or catalog changes. No historical rewrite.
CREATE TABLE dukan_khata.inventory_cache_generation (
    business_id bigint PRIMARY KEY REFERENCES dukan_khata.businesses(id) ON DELETE CASCADE,
    generation bigint NOT NULL CHECK (generation > 0)
);
-- Customers already have (business_id,id), transactions already have a history index.
-- Cursor paging by transaction id should not sort a customer's entire history.
CREATE INDEX idx_credit_unreversed_cursor ON dukan_khata.customer_credit_transactions
    (business_id, customer_id, id DESC) WHERE reversed_at IS NULL;
