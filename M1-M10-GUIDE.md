# Dukaan Khata — M1–M10 Unified Workflows
Release: December 19, 2026 | Spring Boot 4.2.0 / Java 25 + React/Vite

## 1. Scope and design
This release extends the Parts 13–17 source, preserving authentication, owner-scoped businesses, products, ingredient packages, recipes, inventory, purchases, expenses and production history. No V1–V9 migration is changed.

| Workstream | Implementation |
|---|---|
| M1 – Unified inventory navigation | Stock list, Purchases, Movement history, Production history; Add Purchase shortcut |
| M2 – Purchase workflow | Multi-line supplier purchase, invoice total and approximate entered-unit cost, unit conversion, stock receipt and one linked expense; existing payment handling |
| M3 – Expense organization | All, inventory purchase, operating, unclassified, outstanding, partial and unpaid filters; dates, categories and source; payment details per expense |
| M4 – Sidebar | Inventory covers purchase/production; old routes redirect to tabs |
| M5 – Unified day entry | Batch counts, quantity sold, cash, UPI, new credit, recovered credit, notes |
| M6 – Backend transaction | Preview, confirm, all linked production/sales/stock/receipts committed together |
| M7 – Costing and stock | Weighted-average resale COGS, ingredient deduction, recipe version and cost snapshots, optional actual batch yield/sold servings |
| M8 – Duplicate/correction controls | Request UUID + payload matching, expected date revision, explicit increment confirmation, guarded cancellation |
| M9 – Cache/API integration | Existing session + CSRF, owner validation, transaction-aware cache invalidation, server history and summary |
| M10 – Release checks | Java compilation of changed files, live HTTP/database/Redis verification, frontend build/lint/tests and browser smoke testing |

M1–M10 is a unified workflow release, not a complete bookkeeping/accounting system.

## 2. Unzip and preserve your data
1. Stop previous backend/frontend (Ctrl+C in both PowerShell terminals).
2. Save your current source ZIPs and Git work. Take a PostgreSQL/Supabase backup before the production migration. Export any browser-local expenses/day records using their legacy export controls.
3. Extract the new archives into **new folders**. Do not overwrite a running app or vendor dependency directory.
4. Confirm V1–V9 are identical to your prior applied migrations. Only V10 is new: `src/main/resources/db/migration/V10__create_unified_day_entry.sql`. If Flyway reports a checksum mismatch, do not repair/drop schemas blindly; compare your previous sources and review the mismatch first.

## 3. Run after each system restart (Windows PowerShell)
Open a fresh PowerShell in the extracted backend root containing `pom.xml`.

```powershell
java -version
.\mvnw.cmd -version

# Load saved Windows user environment variables without exposing passwords.
$names = @("DB_URL","DB_USERNAME","DB_PASSWORD","REDIS_HOST","REDIS_PORT","REDIS_USERNAME","REDIS_PASSWORD","REDIS_SSL")
foreach ($name in $names) {
    $value = [Environment]::GetEnvironmentVariable($name,"User")
    if (-not [string]::IsNullOrWhiteSpace($value)) {
        [Environment]::SetEnvironmentVariable($name,$value,"Process")
    }
    if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name,"Process"))) {
        Write-Host "$name : MISSING" -ForegroundColor Red
    } else { Write-Host "$name : READY" -ForegroundColor Green }
}
# Development on HTTP localhost only:
$env:COOKIE_SECURE = "false"
$env:CORS_ALLOWED_ORIGINS = "http://localhost:5173"
# Keep your previously configured session timeout if desired:
$env:SESSION_TIMEOUT_SECONDS = "900"
```

If a value is missing, configure it with the correct private credential. DB_URL is the JDBC URL (e.g. `jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require`) and DB_USERNAME is the pooler username. Redis port and TLS must match your Redis endpoint. Do not include passwords in URLs, scripts, ZIPs or screenshots. Example for securely entering and setting the DB password in the current process:

```powershell
$secret = Read-Host "Database password" -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new("", $secret).Password
# Repeat for REDIS_PASSWORD if needed, with the real Redis credential.
```

For production use HTTPS, secure cookies, a narrow allowed origin, and proper secret storage. Current authentication uses server-side cookie sessions; no new JWT configuration is required by this release.

```powershell
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

Wait for successful Flyway migration and 'Started DemoApplication'. In a second PowerShell:
```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
```
Expected status UP. This may be a limited health response; success of authenticated data operations gives additional DB/session evidence.

Frontend terminal, in the extracted React root containing `package.json`:
```powershell
node --version
npm ci
npm run lint
node --test tests/*.test.js
npm run build
npm run dev
```
Open http://localhost:5173. Default Vite proxy sends /api to localhost:8080. Do not open frontend and API using mixed localhost / 127.0.0.1 hostnames; cookies are host-scoped. If Vite uses another port, update CORS_ALLOWED_ORIGINS accordingly and restart backend.

## 4. Workflow examples
### A. Purchase → Inventory → Expenses
Purchase 20 water bottles at total ₹125. The entered-unit cost is ₹6.25. With zero opening stock, inventory rises to 20 at ₹6.25 weighted average. One inventory-purchase expense ₹125 is generated (not a second manual expense); payment amount is recorded separately. At ₹10 selling price, expected revenue is ₹200 and estimated gross margin is ₹75 **if all are sold**. Purchase total is not a second cost of goods sold.

### B. Add Day Entry
1. Configure products and recipes as before. E.g. Tea 1 jar, 80 servings, actual configured milk/water/other ingredient measurements. Track ingredients for automatic deduction.
2. Buy stock in Inventory > Purchases. Enter jar counts and resale quantities in Add Day Entry.
3. For a tracked product selling at ₹10, selling 12 bottles deducts 12; COGS = ₹75, item sales value = ₹120, gross margin on bottles = ₹45. The other 8 bottles remain inventory worth ₹50 at that unchanged cost.
4. Optional actual serving output and actual sold servings calculate proportional batch COGS (based on that batch's actual yield); if actual quantity sold is unknown, batch sales COGS is unknown, not zero. Estimated production revenue is an estimate, not realized sales.
5. Enter actual cash and UPI receipts for today's sales, credit given today, and old credit received separately. Reported sales = cash + UPI + credit given; collections = cash + UPI + old credit recovered. Do not enter recovered credit in cash/UPI again. These amounts are recorded independently from estimated/product sales values and need not match.
6. Preview checks all tracked stock, including shared ingredients across different recipes. Confirm once; backend revalidates and records the entire operation transactionally.
7. Later additions on the same date are increments, never full-day replacements. Confirm the additional-only checkbox. Failed or interrupted HTTP saves can retry the exact same request ID. A stale revision or changed payload with same ID is rejected.
8. For a mistaken entry only, open its history details and cancel with reason. Cancellation is rejected if newer movements would make safe reversal impossible. Do not cancel real consumption or sales to simulate refunds. Linked production cannot be independently cancelled. Production History remains accessible in Inventory.

## 5. New API endpoints
Prefix: `/api/v1/businesses/{businessId}/day-entries`. Use existing login + cookie jar; obtain CSRF token via GET /api/v1/auth/csrf before POST, send header X-CSRF-TOKEN. Money fields use integer paise.
- GET /catalog
- GET /day?date=2026-12-19
- GET /summary?from=2026-12-01&to=2026-12-31
- GET ?page=0&size=20
- GET /{id}
- POST /preview
- POST (base path) – commit
- POST /{id}/cancel – {"reason":"Mistaken quantities"}
- Existing GET /expenses supports categoryType=INVENTORY_PURCHASE or OPERATING_EXPENSE or UNCLASSIFIED_COST and paymentStatus=OUTSTANDING, plus previous filters.

Example request; replace IDs with yours, date with desired local business date, expected revision with GET /day result, recipe version with catalog/preview version, and requestId with a new UUID per intended increment.

```json
{
  "requestId": "2346239d-73ae-40fa-b594-6b8d6688b281",
  "businessDate": "2026-12-19",
  "expectedDailyRevision": 0,
  "production": [
    {"productId": 5, "batchCount": 1, "actualServings": 80, "actualSoldServings": 60, "expectedRecipeVersion": 1}
  ],
  "sales": [{"productId": 6, "quantity": 12}],
  "cashPaise": 50000,
  "upiPaise": 20000,
  "creditGivenPaise": 10000,
  "creditReceivedPaise": 5000,
  "notes": "Daily closing"
}
```
Postman: updated collection + environment in backend/postman. Populate placeholders privately; prior requests remain available.

## 6. Database verification
Run read-only file `verification/verify_m1_m10.sql` in Supabase SQL editor or psql after backup and startup. New tables:
- day_entries (unique business/date/revision and business/request UUID)
- day_entry_production (linked recipe-version production snapshots)
- day_entry_sales (price, weighted average cost and stock-movement snapshot)

Use the existing expense, purchase, production, inventory and movement history tables. V10 has no delete or destructive alteration of the existing data.

## 7. Reproducible integration test
Only run on **disposable local data**, never on your existing Supabase production database. Docker Compose example (existing file):
```powershell
docker compose -f compose.inventory-test.yml up -d
$env:DB_URL="jdbc:postgresql://localhost:15432/postgres"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD=""
$env:REDIS_HOST="localhost"
$env:REDIS_PORT="16379"
$env:REDIS_USERNAME="default"
$env:REDIS_PASSWORD=""
$env:REDIS_SSL="false"
$env:COOKIE_SECURE="false"
$env:CORS_ALLOWED_ORIGINS="http://localhost:5173"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=18080"
```
In another terminal, in the same backend root:
```powershell
python -m pip install httpx
$env:DUKAAN_TEST_URL="http://127.0.0.1:18080"
python verification/verify_unified_http.py
```
The test creates fresh random fixture accounts/businesses, purchases, day entries and cancellations. Shut down and delete disposable data with `docker compose -f compose.inventory-test.yml down` after stopping Java. See verification results file.

## 8. Important boundaries / remaining roadmap
- Historical browser-local day entries and expenses are not silently imported to the ledger (which would risk duplicate transactions and stock deductions). Old local history remains accessible/exportable, separate from new server totals. Older standalone production records remain visible.
- Part 20: customer-level credit settlement and payment reconciliation with the unified server ledger. Existing customer page remains intact, but new aggregate credit is **not** automatically allocated to individual customers.
- Part 21: full profit and financial reports, audited batch carryover/waste, date comparisons, consolidated prior data and operating-cost deduction. Purchase cost must not be deducted twice. New day summary exposes cost fields and distinct reported sales/collection totals; full net profit is not claimed.
- Unknown recipe/ingredient costs or unrecorded actual sold servings are represented as unknown; do not treat them as zero. Tracked quantities are enforced; untracked ingredients cannot give complete production cost.
- Existing APIs and legacy data retained; local UI labels are translated in English/Marathi/Hindi; some dynamic statuses, user names and server error messages may remain English.
- Live verification used a disposable local PostgreSQL and Redis, changed Java sources compiled against the previous matching dependency/class baseline. A clean Maven build of the entire project was unavailable in this restricted environment; rerun `mvnw.cmd clean test` on your machine before deployment. Supabase/Redis production credentials and data were never used. Frontend uses the pre-existing pinned Node dependencies; build has a nonblocking bundle-size warning.
