-- Disposable or restored staging data only. Run with psql -v business=1 -v customer=2
BEGIN READ ONLY;
SET LOCAL statement_timeout='10s';
EXPLAIN (ANALYZE,BUFFERS)
SELECT id,transaction_date,transaction_type,amount_paise,payment_method
FROM dukan_khata.customer_credit_transactions WHERE business_id=:business
AND customer_id=:customer AND reversed_at IS NULL ORDER BY id DESC LIMIT 21;
EXPLAIN (ANALYZE,BUFFERS)
SELECT sales,estimate,cogs,operating,loss,unclassified,collections
FROM dukan_khata.financial_days WHERE business_id=:business
AND day BETWEEN current_date - 29 AND current_date;
EXPLAIN (ANALYZE,BUFFERS)
SELECT revision FROM dukan_khata.day_entries
WHERE business_id=:business AND business_date=current_date ORDER BY revision DESC LIMIT 101;
ROLLBACK;
