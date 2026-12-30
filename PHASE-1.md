# Phase 1 | Browser sessions and production configuration

This source release covers DK01 and DK02. Use this directory containing pom.xml as the project root. No routes, request bodies, stock calculations or database migrations changed. The original ZIP is your rollback copy. The new package excludes compiled output, IDE metadata and non-code scratch files abc and abc3.

## Local React + Spring Boot

Use Java 25. In IntelliJ set the active profile to dev. Keep the existing connection variables for your isolated database and Redis. The existing dev profile defaults to local Redis on 16380 without TLS. If using managed Redis, explicitly set REDIS_SSL=true, host, port, username and password. Do not run the application against a live database for testing. Existing Flyway migrations may execute on startup.

In a fresh PowerShell session with your test service variables set, run from demo.

~~~powershell
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:COOKIE_SECURE = "false"
$env:SESSION_TIMEOUT_SECONDS = "900"
$env:CORS_ALLOWED_ORIGINS = "http://localhost:5173,http://localhost:5174"
.\mvnw.cmd spring-boot:run
~~~

Use localhost consistently for both frontend and API. For one trusted port set only that origin. With no active profile the base configuration defaults to secure cookies and no cross-origin allowlist. Older local run configurations must select dev or explicitly supply local settings.

## Production profile rehearsal on isolated HTTPS staging

Use a separate process. Set SPRING_PROFILES_ACTIVE=prod, COOKIE_SECURE=true, SESSION_TIMEOUT_SECONDS=900, REDIS_SSL=true and CORS_ALLOWED_ORIGINS=https://shop.example.org. Replace the example with the actual frontend origin. Use comma-separated HTTPS origins without paths or trailing slashes. Use the same site for React and API, for example shop.example.org and api.example.org. The existing SameSite=Lax cookie may be withheld across unrelated sites. Do not combine dev and prod. The prod guard rejects missing origins, invalid origins, insecure cookies and timeout changes. Ensure the deployment actually enables prod.

1. From the approved origin, request GET /api/v1/auth/csrf with credentials included. Inspect DUKAN_SESSION for Secure, HttpOnly, SameSite=Lax and Path=/ in browser tools.
2. POST /api/v1/auth/login using the same cookie and the returned CSRF header and token. Check session ID rotation and cookie flags again. Fetch a fresh token before writes. GET /api/v1/users/me should return 200 and X-Session-Timeout 900.
3. Confirm a preflight from an unrelated origin has no Access-Control-Allow-Origin. Confirm login without the CSRF header fails with 403.
4. Pause all polling for over 15 minutes. Verify the next profile request returns 401. With two synthetic owners verify isolation. Change a password and verify both earlier sessions lose access.
5. Keep the last verified artifact and its settings together. If checks fail, hold release and restore the previous staging version. Never turn off Secure in prod to work around a login problem.

## Verification

Run these tests in a clean shell without live credentials or active prod settings. Use Java 25 and Docker Desktop for the isolated suite.

~~~powershell
.\mvnw.cmd "-Dtest=ProductionBrowserPolicyTest,ProductionBrowserConfigTest,LoginCorsTest" test
.\scripts\Test-Isolated.ps1
~~~

The script starts disposable PostgreSQL and Redis and runs clean verify. Check target/surefire-reports for failures and skips, including OwnerWorkflowIntegrationTest and RedisAuthenticationTests.

15 isolated checks of the production policy passed on Java 21. Parsed base, dev and prod YAML defaults passed. Maven 3.9.16 download failed in the review environment. Java 25 compilation, Spring context tests, Docker integration and browser checks remain pending. This package is for testing. The separate inventory rounding issue DK20 remains open.
