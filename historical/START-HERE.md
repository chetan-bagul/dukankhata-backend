> **Current release candidate** — Read RELEASE.md first. Flyway V17 is included. Run scripts/Test-Release.ps1 in an isolated environment before starting the app.

> **Combined Phase 3** — Start with PHASE-3.md. Use the isolated verification script before deployment.

> **Phase 3.1 test release** — Read PHASE-3.1.md first. Startup can apply Flyway V16. Use an isolated test database. Earlier test results do not verify this version.

> **Phase 2** — Read PHASE-2.md for the shared password rules, browser changes and optional proxy setup.

> **Phase 1 update** — Read PHASE-1.md before starting. No frontend changes or new migrations are required for this update. Older installation instructions below apply to earlier releases.

# Dukaan Khata | Eight backend updates

Based on demo (4).zip. This guide supersedes older notes for these eight changes. All existing API paths are preserved. Two things need coordination before use with real data. Apply the React edit change, and take a PostgreSQL backup before Flyway runs V15. No production changes were made during verification.

## Windows quick start

1. Extract into a fresh directory. Open demo/pom.xml in IntelliJ, select Java 25 for both project and Maven. Keep your own Git history and local run settings. If merging, compare CHANGES.txt and include the hidden .github folder.
2. In PowerShell from demo, check the build with the following commands.

```powershell
.\mvnw.cmd -version
.\mvnw.cmd clean test
```

With no integration flags, the default suite needs no PostgreSQL or Redis. For the complete suite use Docker Desktop in Linux container mode and free ports 15432 and 16379. Use an isolated shell without live data service settings.

```powershell
.\scripts\Test-Isolated.ps1
```

This script creates a uniquely named Compose project, enables integration tests for this process only, and tears down its own containers. Do not point integration tests at real data. The supplied Compose uses disposable, local-only services. No global variable changes are required.

3. Update the React project before switching the backend. Replace the example directory below with the folder containing the React package.json. This is needed only for clients editing expenses.

```powershell
node .\compatibility\apply-expense-version.mjs "C:\path\to\my-project"
```

The helper checks both files before writing and creates .bak copies in the React folder. It supports the saved Part 23 and Part 24 layouts. It does not install dependencies. Review changes and restart Vite or rebuild the frontend. If you use another layout, capture detail.version when the form opens and send expectedVersion with the PUT. Preserve zero. Do not fetch a new version silently during save. If an edit conflicts, copy your unsaved text, close the form, fetch the latest record, compare and then resubmit. No automatic retry is performed. Existing clients missing a version cannot safely edit. Creation, cancellation and payment requests retain their existing schemas.

4. Use a staging copy first. Back up the target database and verify it can be restored. V15 adds users.credential_version with a zero default and initializes missing system categories for existing shops. New shops receive defaults in their insert transaction through a database trigger. The migration role needs permission to alter users and create a function and trigger. Leave V1–V14 unchanged. Flyway applies V15 automatically when you start the new backend. Do not run Flyway clean on live data.
5. Keep your existing DB_URL, DB_USERNAME, DB_PASSWORD, REDIS_HOST, REDIS_PORT, REDIS_USERNAME, REDIS_PASSWORD and REDIS_SSL settings. Keep TLS on for cloud Redis. For local HTTP only, in the same PowerShell process as Maven, use the settings below. IntelliJ uses its own run configuration.

```powershell
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:CORS_ALLOWED_ORIGINS = "http://localhost:5173,http://localhost:5174"
$env:SESSION_TIMEOUT_SECONDS = "900"
$env:COOKIE_SECURE = "false"
.\mvnw.cmd spring-boot:run
```

For HTTPS production use the prod profile, COOKIE_SECURE=true, REDIS_SSL=true and CORS_ALLOWED_ORIGINS set to the exact React origin. Remove any old 1800-second override. Production uses INFO and restricts error details. Keep private credentials outside the repo. The former startup Redis write is only available in the redis-test profile.

6. Check /actuator/health, sign in, open existing categories, create a test expense, and try saving the same version from two tabs. The second edit should receive 409. Check a purchase, a day entry and logout. Release frontend and backend together, then refresh any older browser tabs. Retain your previous build and backup. If rollback is necessary after password changes, revoke old sessions before reverting to a backend without credential-version checks. Never restore an old DB over newer financial records without reconciliation.

## Authentication behavior

Registration remains self-service and creates OWNER accounts. The API checks credentials, active owner status and resource ownership separately. STAFF exists for database compatibility and is denied. A foreign business remains hidden. Session checks add a user lookup on authenticated requests. Changes to a password increment a persisted version under a database lock. Current login ends on success. Other logins are rejected on their next protected request. Their Redis records may remain until accessed or expired. Browser inactivity is enforced server-side with a 900-second default. Existing sessions are adjusted on use. Background requests can extend idle time.

Use PUT /api/v1/users/me/password with the authenticated cookie, JSON content type and the current X-CSRF-TOKEN header. First obtain a fresh CSRF token after login from GET /api/v1/auth/csrf. Example field names follow. Use actual input at runtime, without storing passwords in logs.

```json
{"currentPassword":"<existing password>","newPassword":"<different password>"}
```

Registration and password changes require at least 8 Unicode code points and at most 72 UTF-8 bytes. The endpoint verifies the current password and rejects reuse. After success, clear the client login state, get a fresh CSRF token and sign in again. This is a backend API. No new React password screen is included.

Rate limits use Redis atomic counters per operation, keyed by normalized account and remote address. Defaults are five validated attempts per account and 30 per source in a 60-second fixed window, including successes. Login, registration and password change are separate. Configure APP_AUTH_LIMIT_ACCOUNT, APP_AUTH_LIMIT_SOURCE and APP_AUTH_LIMIT_WINDOW if needed. A 429 response includes Retry-After in seconds. Behind a proxy, verify the effective remote address and configure trusted proxy handling before launch. Requests passing through one proxy can otherwise share the source limit.

## Expenses

The category GET is read-only. System categories are created only when writing a shop or applying migration V15. Expense creation retains the original DTO for replay compatibility. PUT /api/v1/businesses/{businessId}/expenses/{id} accepts the original edit fields plus expectedVersion or version from the detail response. Missing version returns 400 and stale version returns 409. A payment or void also advances the version. Updated Postman collections capture expenseVersion from Detail. Run Detail when opening an expense, not immediately before submitting an older edit.

## CI and continuous delivery

Place demo contents at repository root. GitHub Actions runs a clean Java 25 Maven verification with PostgreSQL 16 and Redis 7.4 on pushes, pull requests and manual dispatch. It checks integration suites ran. Successful push or manual builds produce a JAR and checksum artifact. No automatic deployment to AWS or live database is configured.

## Verification scope

Local Maven verification ran on Java 25, Spring Boot 4.2.0, disposable PostgreSQL 16.4 and Redis 6.2.14. See TEST-RESULTS.csv for per-suite counts. The complete run passed 189 tests with zero skips. The separate default run passed 162 and skipped the 27 opt-in cases. V14 to V15 was rehearsed with existing and custom categories. The packaged prod JAR returned UP and 401 for an anonymous shop request. Both patched React snapshots built and passed their existing Node suites (48 and 51). No full browser or live cloud test was performed. Windows PowerShell, Docker Compose and GitHub Actions were not executed here.
