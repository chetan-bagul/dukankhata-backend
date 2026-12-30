# Dukaan Khata | Combined Phase 3 test build

This is a single backend package for 3.1–3.7, based on the Phase 3.1 archive. Earlier security and eight-character password rules are retained. No database was contacted during preparation.

## One final test run on Windows

Open the demo directory in PowerShell. Use JDK 25 on PATH and JAVA_HOME, Docker Desktop in Linux container mode, and a fresh shell with no production credentials, active profiles or custom datasource settings. Ports 15432 and 16379 must be free. Maven Central and Docker images must be available.

~~~powershell
.\scripts\Test-Phase3.ps1
~~~

This runs Test-Isolated.ps1 with disposable PostgreSQL and Redis, Maven clean verify, checks required suites and skipped tests and runs four standalone Java programs. A successful run creates target/phase3-summary.txt. If a test fails check target/surefire-reports. The existing TEST-RESULTS.csv predates these changes. The included script has not run in this environment.

Do not start the app on live data for testing. A normal startup can run Flyway. V16 from 3.1 adds movement_amount and updates the loss view. V1–V16 are unchanged from 3.1. Test V15 to V16 on a restored staging copy as well as a fresh database. Preserve the previous app and a recoverable database backup before rollout.

## Changes and acceptance criteria

| Work | Expected behaviour |
| --- | --- |
| 3.1 Split sales | Three items bought for ₹10 allocate ₹3.33, ₹3.34, ₹3.33. |
| 3.2 Purchase cost | Restocking starts from the last rounded balance. One new ₹1 item after the first sale gives ₹7.67. Dashboard and inventory sum per-item rounded values. If eight decimal places cannot represent a receipt to the paise, the request fails instead of silently changing value. |
| 3.3 Profit | ₹100 in sales less ₹62.50 cost yields ₹37.50 before overhead. Purchase payments affect cash flow. They do not reduce profit a second time. Unknown costs leave profit unavailable. Sales overflow produces a business error. |
| 3.4 Payments | A newly created initial payment and its matching standalone retry share a key. Posted payments cannot exceed the outstanding amount. Replaying a voided payment does not restore it. |
| 3.5 Rollback | The new integration suite rejects an overpayment after purchase writes and checks seven tables are empty for that shop. A stock version or quantity mismatch aborts the transaction. |
| 3.6 Duplicates | Concurrent retries of the same purchase must produce one receipt and one expense. Expense edits record the request before commit. A matching replay returns current state without applying another edit. |
| 3.7 Regression | New financial, purchase, rollback and replay tests are included. CI checks that core suites actually execute. |

## Client contract

No route or body shape changed. An edit needs expectedVersion (zero is valid) and a fresh requestId per logical edit. Preserve that ID and the identical payload only for a retry. If a user changes the payload generate a new ID. Reusing a successful edit ID for a different edit returns 409. A stale version also requires reloading the expense. Refresh the form from the response. Only new edits and initial payments have the extra replay records. Older operations are not backfilled. No React source was updated.

## Local evidence

Java 21 isolated checks passed for 3,555 sale splits plus fractional and shared inventory, 11 baseline calculations, 19 receipt and financial assertions, and 22 password checks. All 205 main and test Java sources passed syntax parsing. Temporary Java copies omitted framework annotations and supplied the generated constructor. An expense service simulation with test doubles passed retries, stale edits and overpayment checks. These results do not verify persistence or transaction boundaries.

The Maven 3.9.16 wrapper download failed. Java 25, Docker and PowerShell were unavailable here. The full build, JPA queries, migration, concurrent writes, database rollback, real Redis, browser and HTTPS checks remain pending. This is a test build.
