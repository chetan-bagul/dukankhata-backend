#!/bin/sh
# CI only, inside the disposable PostgreSQL container on a Unix socket.
set -eu
test "${DK_EPHEMERAL:-}" = yes || exit 2
test -z "${PGHOST:-}" || exit 2
export PGUSER=postgres
copy=dk_restore_$$
dump=$(mktemp)
trap 'rm -f "$dump"' EXIT
pg_dump --format=custom --no-owner -f "$dump" postgres
createdb "$copy"
pg_restore --exit-on-error --no-owner -d "$copy" "$dump"
snapshot() {
  psql -XAtq -v ON_ERROR_STOP=1 -d "$1" <<'SQL'
SELECT count(*) FROM dukan_khata.businesses;
SELECT count(*),sum(total_paise) FROM dukan_khata.purchases;
SELECT count(*),sum(amount_paise) FROM dukan_khata.expenses;
SELECT count(*),sum(amount_paise) FROM dukan_khata.expense_payments;
SELECT count(*),sum(round(current_quantity*average_unit_cost,2)) FROM dukan_khata.inventory_items;
SELECT count(*),sum(movement_amount) FROM dukan_khata.stock_movements;
SELECT count(*),sum(sales),sum(cogs),sum(loss) FROM dukan_khata.financial_days;
SELECT count(*),sum(costing_revision),sum(manual_unit_cost) FROM dukan_khata.ingredients;
SELECT count(*),sum(recipe_cost_paise),sum(consumption_cost_paise) FROM dukan_khata.production_batch_ingredients;
SELECT count(*),sum(generation) FROM dukan_khata.inventory_cache_generation;
SQL
}
original=$(snapshot postgres)
restored=$(snapshot "$copy")
test -n "$original" && test "$original" = "$restored" || exit 1
echo "Restore check passed for selected counts and balances"
