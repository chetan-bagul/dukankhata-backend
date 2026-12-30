-- Verify the credit migration, transaction totals, and their daily reconciliation.
SELECT version, description, success
FROM dukan_khata.flyway_schema_history
WHERE version = '11';

SELECT business_id, id, name, phone, opening_balance_paise, active
FROM dukan_khata.credit_customers
ORDER BY id;

SELECT business_id, customer_id, transaction_date, transaction_type,
       amount_paise, product_credit_paise, cash_advance_paise, payment_method, day_entry_id
FROM dukan_khata.customer_credit_transactions
ORDER BY id;

SELECT business_id, business_date, revision, status, credit_given_paise,
       credit_received_paise, cash_advance_paise, reported_sales_paise, collection_paise,
       collection_paise - cash_advance_paise AS net_collection_paise
FROM dukan_khata.day_entries
ORDER BY business_date DESC, revision DESC;

-- An empty result means the linked credit totals agree with the active day entries.
SELECT d.business_id, d.id
FROM dukan_khata.day_entries d
LEFT JOIN dukan_khata.customer_credit_transactions t
    ON t.business_id = d.business_id AND t.day_entry_id = d.id
WHERE d.status = 'ACTIVE' AND d.credit_ledger_linked
GROUP BY d.business_id, d.id
HAVING d.credit_given_paise <> COALESCE(sum(t.product_credit_paise), 0)
    OR d.cash_advance_paise <> COALESCE(sum(t.cash_advance_paise), 0)
    OR d.credit_received_paise <> COALESCE(sum(t.amount_paise) FILTER (WHERE t.transaction_type = 'PAYMENT'), 0);
