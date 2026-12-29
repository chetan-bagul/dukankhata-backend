# Dukaan Khata RC6 | Portfolio backend

This candidate needs a real Windows Maven build and Docker run. Keep RC5 and its verified V16 backup separately. There is no frontend or cloud subscription in this bundle. No existing Git history is included.

## First run in Windows PowerShell

Start Docker Desktop and use a fresh RC6 directory. End the RC5 JVM with Ctrl+C. If the disposable RC5 containers still occupy 15432/16379, save anything you need before using Stop-LocalQA.ps1 from RC5. REMOVE discards that temporary test data.

From the extracted RC6 folder run these commands one at a time.

~~~powershell
git init -b main
git status --short
docker compose -f compose.demo.yml config --quiet
powershell.exe -NoProfile -File .\Start-LocalQA.ps1
~~~

Wait for the Maven tests, temporary restore and version checks to finish, then leave that window open. The local launcher uses Java 25 and a private test configuration. In another RC6 terminal run the following.

~~~powershell
.\scripts\Check-RC6.ps1
Get-Content .\target\release-summary.txt
.\scripts\Start-DockerDemo.ps1
~~~

The existing k6 scripts and Postman collection target the Windows JVM at port 8080. The separate Docker demo at http://127.0.0.1:18080/actuator/health runs the same tested JAR against an independent pair of temporary databases. Its fixed sample credentials are for this isolated demo only. No database ports are published. Do not use real data. To stop and discard only the separate Docker demo use:

~~~powershell
docker compose -f compose.demo.yml down -v
~~~

For regression testing on the Windows JVM use Run-Costing.ps1, Run-Transactions.ps1, Measure-Auth-v2.ps1 and Run-Load100.ps1 from k6, one at a time with time for rate limits to reset. For the optional 30 minute run use .\k6\Run-RC6-Soak30.ps1 from the project root. The optional scripts\Rehearse-RC6-V18-v2.ps1 requires -BackupFolder pointing at the existing private V16 backup directory. It restores into a separate temporary local database. Never commit a backup or send it to GitHub.

## What changed

* Boot 4.2.1, pgJDBC 42.7.15, Tomcat 11.0.30, Spring Framework 7.1.1 and Security 7.2.1 are requested. Check-Package.ps1 verifies five resolved JARs after Maven. A version check is not a vulnerability scan.
* A plain unprofiled application launch is blocked. The prod profile checks database TLS and CA file readability, Redis credentials and transport, browser settings and migration opt-in before bean initialization. See deploy/README.md for Linux staging. Never reuse live credentials in development.
* All 18 migration scripts remain unchanged. RC5 tests are historical results. Repeat them for this build.
* GitHub Actions now builds and checks the Docker image and runs a vulnerability scan. Artifact upload requires a passing job. No remote deployment is enabled. Review the workflow and repository contents before pushing. The Git ignore file does not inspect file contents.
* Local Docker checks require access to Maven Central and Docker Hub. If the build fails, keep the first error and avoid running the older JAR under the new name.

## Registration checks

The launcher requires three registration tests. Six independent registrations must reach the encoder together with only five pool connections. They must have no bound Spring transaction resources during hashing. Two HTTP requests with the same normalized email meet at a barrier inside the encoder. Both must have passed the lookup. The test checks for zero active Spring transactions at encode time, one 201, one 409, exactly one stored account and a successful login. A separate test checks that a known email is rejected before encoding. PostgreSQL uk_users_email remains the final uniqueness check. The new code keeps BCrypt cost 12, the five-connection Hikari pool and existing session and throttle policies.

## Verify and test

In a second terminal in this same directory run the following command.

~~~powershell
.\scripts\Check-RC6.ps1
~~~

Expect DukaanKhata-RC6-LocalQA and UP. The marker identifies the local profile and is not a security credential.

Run .\k6\Measure-Auth-v2.ps1 and confirm LOCAL. Use the same computer and settings as RC2, with no other load. The script creates two groups of 25 disposable owners. Check the printed exit code, completed owners, and the aggregate auth-report.txt. Compare several runs at least 60 seconds apart. Higher BCrypt concurrency can increase CPU use. A decline in sampled waiters alone cannot establish an improvement. Compare latency, failures and CPU too.

Import only the two RC6 JSON files directly inside postman. Select Dukaan Khata | RC6 Local QA. Clear cookies for 127.0.0.1. Run the whole collection from the first request in order, once. The health check verifies the marker. Expect 104 default checks and 22 optional examples. Leave manualRequest empty. Use the desktop app with cookies enabled.

Run the smoke script first. Type LOCAL at its prompt. Only after it passes, run the second command and type LOCAL again.

~~~powershell
.\k6\Run-Smoke.ps1
.\k6\Run-Load10.ps1
~~~

The scripts verify the local marker, create one or ten owners and shops, then measure reads for one or five minutes per user. The tests use empty shops. Run results from older builds do not establish RC6 performance. The 10-user test requires every user to finish at least 100 rounds. Both tests require zero HTTP failures, successful checks, mean read latency below 300 ms and p95 below 500 ms.

After authentication, run .\k6\Run-Transactions.ps1 and then .\k6\Run-Load100.ps1 separately. Wait at least 60 seconds after other authentication traffic before starting the load run. Each script needs the matching RC6 server marker. The read test uses staggered sign-ins. Keep any failed results alongside successful ones.

## Finish

Stop the JVM with Ctrl+C. Run .\Stop-LocalQA.ps1 and confirm REMOVE only to discard the RC6 Docker test data. Shut down the temporary stack before repeating the full launcher. If a build fails, inspect the first error and target/surefire-reports. Never share credentials, cookies or full connection strings.

## Costing and release status

Run .\k6\Run-Costing.ps1 separately after startup. Allow the registration limit to reset between suites. Use only disposable test data.

Before deployment take a real backup and restore into isolated staging. Verify Flyway history through V16, run normal validation and upgrade there, compare stock, profit and existing financial records, and verify rollback from backup. Never edit migration history or run repair to force a match. The SQL rehearsal used synthetic data only. Prior release guides are historical.
