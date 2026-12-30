# Phase 3.1 | Stock costing test release

Start from this demo folder. It includes the Phase 2 eight-character minimum. No frontend or API payload changes are needed. Your original ZIP has not been modified.

## What changed

For tracked stock deductions the movement amount is now the opening stock value rounded to paise minus the closing stock value rounded to paise. Both values use the same stored weighted-average unit cost. Rounding each deduction independently used to lose one paisa when selling three items bought for ₹10.

| Sale | Opening | Cost | Remaining |
| --- | ---: | ---: | ---: |
| 1 | ₹10.00 | ₹3.33 | ₹6.67 |
| 2 | ₹6.67 | ₹3.34 | ₹3.33 |
| 3 | ₹3.33 | ₹3.33 | ₹0.00 |

The average unit cost remains unchanged during sales. Day Entry previews track available quantities per inventory item in posting order, including shared ingredients across production and cup sales. Shortage estimates remain visible but the save must reject insufficient stock. Reversals use the original movement amounts. The receipt calculation, estimated costs for untracked products and partial-batch serving allocation are unchanged. This fix reconciles against the rounded carrying value. It does not address differences between an invoice and a very large quantity multiplied by an average stored to eight decimals.

## Before starting Spring Boot

Flyway is enabled. Starting the application against an existing database can apply V16 automatically. Use an isolated PostgreSQL copy first. Do not use live database credentials for these checks. Keep a restorable backup and the previous application version before upgrading any shared database.

V16 adds a nullable movement_amount in rupees to stock_movements and replaces the base_financial_events view to use stored amounts for waste and damage. Migration requires permission to alter the table and replace the view. No previous migration changed. Historical rows stay null and use their previous calculation. There is no historical recalculation or backfill. Do not remove an applied migration or use Flyway clean on real data. For rollback restore the pre-upgrade test snapshot with its matching application version.

## Run verification

Use Java 25 with Docker Desktop and a fresh PowerShell window in demo, with no production environment variables.

~~~powershell
.\mvnw.cmd "-Dtest=SplitStockTest" test
.\scripts\Test-Isolated.ps1
~~~

Check target/surefire-reports for failures and skipped suites. The integration test FinancialIntegrationTest.threeSalesReconcilePreviewHistoryProfitReplayAndReversal checks the allocation, saved amounts, replay, profit and cancellation. Also rehearse the V15 to V16 upgrade on a disposable copy and compare old history, loss and ingredient reports before and after.

For manual verification, create a test shop and a tracked product priced at ₹10 per piece. Purchase three pieces for ₹10 total. Preview and save three separate additional Day Entries, one piece and ₹10 cash each. Refresh the revision and use a distinct request ID for each new sale. Confirm costs of 333, 334 and 333 paise and unchanged costs on request replay. With no other transactions, expect ₹30 sales, ₹10 cost, ₹20 profit and zero pieces. Cancel the last entry. Expect one piece left and ₹6.67 cumulative cost.

## Evidence and limitations

The Java 21 arithmetic harness ran 3,555 split scenarios, fractional ingredient and preview checks, the existing 11 assertions and the 20-bottle ₹125 case. It used temporary calculation sources with Spring annotations removed and Lombok's constructor supplied explicitly. All 202 main and test Java files passed syntax parsing. The Java 25 Maven build, PostgreSQL migration, Spring wiring, Redis and browser verification remain pending. The Maven wrapper download failed here and Docker was absent. The older TEST-RESULTS.csv is historical only.
