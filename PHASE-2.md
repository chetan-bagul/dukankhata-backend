# Phase 2 | Test release

Start with this demo folder, including .mvn and .github. Preserve your own environment variables and any later local changes. Follow PHASE-1.md for the dev profile. No new database migration or route. Use disposable data for verification.

## DK03 | Registration and change

POST /api/v1/auth/register validates password. PUT /api/v1/users/me/password validates newPassword. Both use NewPasswordPolicy at the DTO and service boundaries. The minimum is 8 Unicode code points. The maximum is 72 UTF-8 bytes for the existing BCrypt setup. Blank, malformed, NUL-containing, single-character repetitions and a small local list of predictable values fail. The original string is hashed unchanged. No password is transmitted to a third party. This starter list cannot identify every compromised password. An approved maintained breach list is still needed for broader screening.

Login and currentPassword keep their old rules. Existing hashes need no reset. Changing a password still requires the correct current password and a different replacement. The credential version is incremented and other devices should receive 401 on their next protected request.

### React

No frontend source was included in this release. Update signup and new-password help text and validation only. Remove earlier 12 or 15 character checks there. Retain credentials and CSRF headers. Do not trim passwords or apply this minimum to login. Browser-side checks for new values can use the following.

~~~js
const longEnough = Array.from(value).length >= 8;
const fitsBcrypt = new TextEncoder().encode(value).length <= 72;
~~~

Show the backend field message from data.password or data.newPassword on validation HTTP 400. Do not log form values. After a successful change clear login state and fetch fresh CSRF before sign-in.

## DK04 | Optional reverse proxy

No action for local React. For one Nginx reverse proxy terminating HTTPS on the same trusted machine, the optional SPRING_PROFILES_ACTIVE=prod,loopback-proxy binds the app to 127.0.0.1. Keep Phase 1 production settings. Never use this profile for a load balancer or separate containers. Ensure untrusted processes cannot connect to the backend. The trusted HTTPS location must replace client-supplied forwarded headers. Example directives within that location follow.

~~~nginx
proxy_pass http://127.0.0.1:8080;
proxy_set_header Host $host;
proxy_set_header X-Forwarded-For $remote_addr;
proxy_set_header X-Forwarded-Proto $scheme;
proxy_set_header Forwarded "";
proxy_set_header X-Forwarded-Host "";
proxy_set_header X-Forwarded-Port "";
~~~

Confirm the public backend port is closed and separate test clients have separate source counters. The existing limiter counts validated requests, including successes, independently per operation. Defaults are 5 per account and 30 per source in 60 seconds. Expect 429 with Retry-After when exceeded. The production log configuration suppresses request details and bind values. SessionPrincipal now redacts its string representation. Check staging logs for sensitive headers, request bodies and query parameters, including at the proxy.

## Verification status

22 standalone checks passed on the actual Java policy with Java 21. The embedded Lua counter script passed a simulation with stubbed Redis calls, including both thresholds, retry time and simulated expiry. The proxy YAML and loopback matcher passed static checks. These checks do not prove live network, Spring or Redis behaviour.

Use Java 25 with a clean test shell and Docker Desktop. Run in demo.

~~~powershell
.\mvnw.cmd "-Dtest=NewPasswordValidationTest,LoginCorsTest,ProductionBrowserConfigTest,ProductionBrowserPolicyTest" test
.\scripts\Test-Isolated.ps1
~~~

Check target/surefire-reports for failures and skips. OwnerWorkflowIntegrationTest covers both new-password fields, login and upgrade of a synthetic legacy account, two-device revocation, owner isolation and rate limiting. RedisAuthenticationTests covers session handling. The Java 25 suite could not run here because Maven 3.9.16 could not be downloaded. The runtime had Java 21 and no Docker. Live HTTPS, browser, logging and proxy checks remain open. No production systems were contacted.
