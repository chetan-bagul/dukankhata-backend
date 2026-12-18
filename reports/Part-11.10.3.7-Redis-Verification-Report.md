# Part 11.10.3.7 Redis cache verification

**Completed.** Newman exercised the Ingredient Package API while authenticated `redis-cli` queries inspected the cache in the existing `dukan-khata-redis` container. The isolated run used PostgreSQL 17, Flyway and Redis 8.

| Check | Evidence |
|---|---|
| List and detail misses | Both keys were absent before the cold reads and present afterward with fresh TTLs. |
| List and detail hits | Repeated GETs returned equivalent DTO data. Raw values stayed equal and TTLs did not reset. The Java Redis regression also observed one repository load across repeated reads. |
| Active and archived filters | Results matched the requested status. Redis scan found the single shared list key. |
| Create | Immediately removed the primed list key. The next GET repopulated it with the new package. |
| Update, archive and restore | Immediately removed both keys. Fresh reads verified quantity, base unit and active status. The two refreshed values after update contained the new package name. |
| Failed validation | The HTTP 400 update left both Redis values byte-for-byte unchanged. |
| Ownership isolation | Owner B received 404 for both reads and all four mutations. Redis snapshots remained identical. PostgreSQL inspection in the isolated run and the live cache refill confirmed the expected package state and absence of an unauthorized insert. |
| TTL and natural expiration | Both live entries started at 300 seconds and fell to 297. No package GETs ran during the wait. Both keys expired while the 1,800-second session remained valid. Authenticated GETs rebuilt equivalent data with fresh TTLs. The isolated expiration check also passed. |

The initial run reproduced stale data immediately after restore. Spring Data Redis 4.2.0 queued cache deletion asynchronously, so the transaction synchronization could return before Redis removed the values. The transaction-aware cache manager now completes the Redis writes synchronously. The regression verifies retention without a commit callback and removal after commit. Invalid request validation verifies cache preservation before the service executes.

The CSV records **23 isolated and 22 live passed observations**. No TTL, cache prefix, serialization format, session configuration or logging level was changed by the fix.

- [Combined Redis CSV](Part-11.10.3.7-Redis-Cache-Report.csv)
- [Live Redis CSV](Part-11.10.3.7-Live-Redis-Cache-Report.csv)
- [Java regression CSV](Part-11.10.3-Regression-Test-Report.csv)
