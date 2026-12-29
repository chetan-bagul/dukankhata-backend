ALTER TABLE dukan_khata.credit_customers ADD COLUMN notes varchar(500) NOT NULL DEFAULT '';
ALTER TABLE dukan_khata.customer_credit_transactions
  ADD COLUMN reversed_at timestamptz,
  ADD COLUMN reversal_reason varchar(500),
  ADD COLUMN reversed_by bigint REFERENCES dukan_khata.users(id),
  ADD CONSTRAINT valid_credit_reversal CHECK (
    (reversed_at IS NULL AND reversal_reason IS NULL AND reversed_by IS NULL) OR
    (reversed_at IS NOT NULL AND reversed_by IS NOT NULL AND day_entry_id IS NULL
      AND reversal_reason IS NOT NULL AND length(trim(reversal_reason))>0));
CREATE INDEX credit_active_by_date ON dukan_khata.customer_credit_transactions
  (business_id, transaction_date,customer_id) WHERE reversed_at IS NULL;

-- The daily ledger owns sales. The customer ledger owns actual receipts, including
-- payments awaiting Day Entry. Legacy daily entries have no individual allocations.
CREATE VIEW dukan_khata.financial_events AS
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
  round(abs(quantity)*unit_cost*100)::bigint,0
FROM dukan_khata.stock_movements WHERE movement_type IN ('WASTAGE','DAMAGE');

CREATE VIEW dukan_khata.financial_days AS
SELECT business_id,day,sum(sales) sales,sum(estimate) estimate,
 sum(cash+cash_recovery) cash,sum(upi+upi_recovery) upi,sum(bank_recovery) bank,
 sum(given) given,sum(recovery) recovery,sum(advances) advances,sum(pending_credit) pending_credit,
 sum(cash+upi+recovery) collections,sum(cash+upi+recovery-advances-paid) cash_flow,
 sum(operating) operating,sum(purchases) purchases,sum(paid) paid,sum(loss) loss,
 sum(unknown_cost) unclassified,
 CASE WHEN bool_and(cost IS NOT NULL) THEN sum(cost) END cogs
FROM dukan_khata.financial_events GROUP BY business_id,day;
