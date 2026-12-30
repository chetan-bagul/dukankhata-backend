-- No backfill. Preserve the historic calculation for pre-V16 rows.
ALTER TABLE dukan_khata.stock_movements
  ADD COLUMN movement_amount numeric(32,2)
  CHECK (movement_amount >= 0 AND movement_amount <> 'NaN'::numeric);

-- V13 renamed V12's original event view. Preserve every branch except loss valuation.
CREATE OR REPLACE VIEW dukan_khata.base_financial_events AS
SELECT business_id,business_date AS day,reported_sales_paise AS sales,
  estimated_production_revenue_paise+quantity_sales_revenue_paise AS estimate,
  cash_paise AS cash,upi_paise AS upi,credit_given_paise AS given,
  CASE WHEN credit_ledger_linked THEN 0 ELSE credit_received_paise END AS recovery,
  0::bigint AS cash_recovery,0::bigint AS upi_recovery,0::bigint AS bank_recovery,
  0::bigint AS advances,0::bigint AS pending_credit,cogs_paise AS cost,
  0::bigint AS operating,0::bigint AS purchases,0::bigint AS paid,
  0::bigint AS loss,0::bigint AS unknown_cost
FROM dukan_khata.day_entries WHERE status='ACTIVE'
UNION ALL
SELECT business_id,transaction_date,0,0,0,0,0,
  CASE WHEN transaction_type='PAYMENT' THEN amount_paise ELSE 0 END,
  CASE WHEN payment_method='CASH' THEN amount_paise ELSE 0 END,
  CASE WHEN payment_method='UPI' THEN amount_paise ELSE 0 END,
  CASE WHEN payment_method='BANK_TRANSFER' THEN amount_paise ELSE 0 END,
  cash_advance_paise,CASE WHEN day_entry_id IS NULL THEN product_credit_paise ELSE 0 END,
  0,0,0,0,0,0
FROM dukan_khata.customer_credit_transactions WHERE reversed_at IS NULL
UNION ALL
SELECT business_id,expense_date,0,0,0,0,0,0,0,0,0,0,0,0,
  CASE WHEN category_type='OPERATING_EXPENSE' THEN amount_paise ELSE 0 END,
  CASE WHEN category_type='INVENTORY_PURCHASE' THEN amount_paise ELSE 0 END,0,0,
  CASE WHEN category_type='UNCLASSIFIED_COST' THEN amount_paise ELSE 0 END
FROM dukan_khata.expenses WHERE status='ACTIVE'
UNION ALL
SELECT p.business_id,p.payment_date,0,0,0,0,0,0,0,0,0,0,0,0,0,0,p.amount_paise,0,0
FROM dukan_khata.expense_payments p JOIN dukan_khata.expenses e
ON p.business_id=e.business_id AND p.expense_id=e.id
WHERE p.status='POSTED' AND e.status='ACTIVE'
UNION ALL
SELECT business_id,(created_at AT TIME ZONE 'Asia/Kolkata')::date,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,
  coalesce(movement_amount*100,round(abs(quantity)*unit_cost*100))::bigint,0
FROM dukan_khata.stock_movements WHERE movement_type IN ('WASTAGE','DAMAGE');

