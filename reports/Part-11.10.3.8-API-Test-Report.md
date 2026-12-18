# Part 11.10.3.8 Ingredient Package API verification

**Completed.** Newman 6.2.3 ran the Postman v2.1 collection on the configured backend at `http://localhost:8080` and on the rebuilt application with disposable PostgreSQL and Redis.

| Verification run | Collection requests | Passed assertions | Failed assertions | Blocked scenarios |
|---|---:|---:|---:|---:|
| Live backend | 73 | 226 | 0 | 0 |
| Isolated backend | 73 | 226 | 0 | 0 |

The final evidence covers **194 HTTP requests**, including 146 collection requests, 30 fixture and cleanup requests, 12 expiration sequence requests and 6 read-only audit requests. Newman passed all 452 Postman assertions. The audit passed all 20 assertions. The Redis and JUnit observations are reported separately.

All six package APIs passed with the expected status, DTO fields, active and archived filters, and idempotent archive and restore behavior. All 30 requested negative scenarios passed, including normalized duplicate names, precision and field validation, missing or invalid IDs, wrong parent, archived-parent operations, malformed JSON and unsupported methods. The Spring MVC controller reports body validation through its existing `Invalid request parameters` envelope when path constraints and request-body validation are checked together.

Owner A authenticated with the session cookie and a refreshed CSRF token and verified ownership of business 1 and access to ingredient 66 and package 41. Package 41 was read-only throughout. Missing and invalid cookies returned 401 on cached reads. Missing and invalid CSRF tokens returned 403 on authenticated writes. Owner B used a separate session, did not own business 1, and received 404 with no resource data on all six cross-owner requests.

The live cleanup archived package 47 and child package 46, then restored disposable ingredient 69. Earlier diagnostic packages 43, 44 and 45 were archived and disposable ingredient 68 was restored. The live audit verified cleanup and that no row matched Owner B's unauthorized create. Archived rows remain because package deletion is implemented as archive. The isolated test containers were removed. Existing sessions were preserved.

Maven Wrapper clean compile and test-compile succeeded. The post-fix regression passed all 69 tests, including the 66 original unit tests, the application context test, and both Redis integration tests. Recipe caching work remains outside this verification.

- [Combined Newman and audit JSON](Part-11.10.3.8-Postman-Test-Report.json)
- [Live Newman and audit JSON](Part-11.10.3.8-Live-Postman-Test-Report.json)
- [Postman collection](Part-11.10.3.8-Postman-Collection.json)
- [Credential-free environment template](Part-11.10.3.8-Postman-Environment.json)
