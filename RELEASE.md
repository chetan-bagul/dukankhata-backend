# Dukaan Khata | Phases 4–11 release candidate
28 December 2026 · Based on DukaanKhata-Phase-3.zip · Test before deployment

## First run on Windows

Extract the complete archive to a new directory. Open demo in IntelliJ. Keep an untouched copy of the previous release and compare any local edits before merging. Use JDK 25 for JAVA_HOME, java, javac and Maven. Start Docker Desktop in Linux container mode. Open a clean PowerShell session in demo, without cloud credentials, active Spring profiles or external service overrides. Keep ports 15432 and 16379 free. Maven Central, the wrapper distribution and container images must be reachable.

~~~powershell
.\scripts\Test-Release.ps1
~~~

This script runs Maven clean verify with disposable PostgreSQL 16 and Redis, verifies a restore into a second local database, checks required suites for skips and runs five standalone test programs. Look for target/release-summary.txt from this run. If it fails, inspect target/surefire-reports locally. Never share passwords, session cookies, tokens or complete logs. The older TEST-RESULTS.csv is historical. GitHub Actions expects the contents of demo, including .github, at the repository root. It does not publish to AWS.

**Do not launch the application against live data to run tests.** Normal startup applies Flyway. This archive includes V16 from Phase 3.1 and the new V17. If using a V15 database, rehearse both migrations on a restored staging copy. V17 adds a per-business inventory generation table and an index on unreversed credit history. No historical data is rewritten. Index creation can delay writes, so measure it on a realistic copy and schedule the upgrade. Stop older writers during cutover. An older application does not advance the cache generation. Use an isolated Redis instance for the rehearsal.

## Changes and evidence still required

| Phase | Delivered | Remaining verification |
| --- | --- | --- |
| 4 | V17, query plans, disposable dump and restore comparison | Record restore time, table counts, totals and query plans on realistic staging data. |
| 5 | Reusable date and cursor validation, separate dashboard and credit read service, removal of unused application controller annotation | Verify real Spring mappings and compare representative responses. |
| 6 | Typed response records for three new routes and continuation for daily revisions | Verify frontend mapping and owner isolation with two synthetic shops. |
| 7 | Inventory cache keys include the committed database generation. Production Redis timeouts default to 3 seconds to connect and 2 seconds per command. Pool wait defaults to 5 seconds. | Test Redis downtime, slow responses, multi-instance invalidation and recovery. |
| 8 | Bounded dashboard, customer summaries, history pagination and a joined production ingredient query. Standalone production previews use repeatable-read snapshots. Saves retain locking and stock checks. | Review verification/plans.sql and time representative workloads. The 1,000-customer fixture measures sequential reads only. |
| 9 | Expanded CI, Redis tests, API service tests, 101-revision coverage, recovery and regression helpers | Obtain a clean Java 25 run, check dependencies, test browser workflows and document results. |
| 10 | Linux staging templates, SHA-256 verification, application health and conditional rollback | No cloud machine, DNS or TLS configured. Follow deploy/README.md on an isolated staging host. |
| 11 | Scheduled aggregate metrics, local health timer and warning thresholds | Test alert delivery separately. No email, third-party monitor or pager has been configured. |

## API adoption

All paths below start with /api/v1/businesses/{businessId}. Continue sending the existing session cookie. No password, CSRF or ownership rules were changed. Registration and password changes retain the eight-character minimum. The legacy routes are still available. Clients must opt in to the new reads for the performance benefit. No React source was changed.

| GET path | Response inside data |
| --- | --- |
| /dashboard/summary | Current day in India and preceding 29 days by default. Supply from and to as YYYY-MM-DD for 1–366 days. Fields include from, to, salesPaise, costPaise, operatingPaise, lossPaise, collectionsPaise, profitPaise and usesEstimates. Unknown profit stays null. |
| /customers/summary?size=20 | content contains id, name, active and balancePaise. No nested transactions or phone numbers. |
| /customers/{customerId}/history?size=20 | content contains id, transactionDate, transactionType, amountPaise and paymentMethod. Reversed transactions are excluded. |
| /day-entries/day?date=2026-12-28 | First 100 revisions plus hasMore and nextBeforeRevision. Repeat with the same date and beforeRevision equal to nextBeforeRevision. |

Both customer endpoints return records in descending ID order. Send before equal to nextCursor for the next page. Valid size is 1–100. Stop when hasMore is false. Refresh from the beginning to see newer records. Values named Paise use integer paise. Keep requestId stable only for identical retries. See PHASE-3.md for version handling.

## Inventory and reporting checks

1. Repeat the three-bottle ₹10 sale, refund, payment retry and cancellation cases from Phase 3. Compare dashboard and full report over identical dates.
2. Warm an inventory item and summary in two sessions. Post an adjustment, then verify fresh reads from both sessions. Roll back an adjustment and verify the generation stays unchanged. Previous Redis keys may remain for their 30–60 second TTL. The current generation makes them unreachable. A generation lookup adds one indexed database read per cached read. Compare latency with APP_INVENTORY_CACHE_READS_ENABLED=false before deciding whether to enable it on the target host.
3. Verify new inventory keys cannot overlap restored environments by using separate Redis services. If a database restore reuses an earlier generation, never reuse the pre-restore Redis data. Reauthenticate clients after the restore.
4. Test a missing ingredient, multiple batches sharing ingredients and concurrent preview/save. A preview may age before a save. Re-preview when the backend reports a conflict.
5. Stop only the disposable Redis service for a separate failure drill. Authentication and rate limits depend on it. No protected action should succeed without a valid session. Check recovery after restarting. Inventory read fallback alone does not maintain authentication during a Redis outage.

## What was actually run

Isolated Java 21 checks passed 307 date and cursor assertions, 3,555 stock split scenarios, shared and fractional checks, 11 cost checks, 19 financial checks and 22 password checks. All 212 main/test Java sources passed syntax parsing. Temporary copies omitted framework annotations and replaced unavailable framework dependencies for the service compilation check. Static checks passed for migration sequence, required suite names, health response parsing, YAML, shell syntax and systemd unit definitions.

The Maven 3.9.16 wrapper could not download here. Neither a complete Java 25 build nor database, Redis, Docker, browser, PowerShell, performance or cloud tests ran. There is no measured capacity or production approval. The archive is source code, not a built JAR.
