# Run from a new PowerShell window. Changes apply only to this process.
param([switch]$StartApi)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
    throw 'Stop the existing API on port 8080 before testing.'
}
docker compose -f compose.inventory-test.yml up -d --wait
if ($LASTEXITCODE -ne 0) { throw 'Could not start the disposable database and Redis.' }

# Prevent inherited deployment settings from redirecting these tests.
Get-ChildItem Env: | Where-Object {
    $_.Name -match '^(SPRING_|REDIS_|DB_|APP_INVENTORY_|TEST_REDIS_PORT$)'
} | ForEach-Object { Remove-Item "Env:$($_.Name)" }
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:15432/postgres'
$env:SPRING_DATASOURCE_USERNAME = 'postgres'
$env:DB_PASSWORD = 'local'
$env:REDIS_HOST = '127.0.0.1'
$env:REDIS_PORT = '16379'
$env:REDIS_SSL = 'false'
$env:COOKIE_SECURE = 'false'
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SERVER_PORT = '8080'
$env:APP_INVENTORY_CACHE_READS_ENABLED = 'true'
$env:RUN_REDIS_AUTH_TESTS = 'true'
$env:RUN_PART11_INTEGRATION = 'true'
$env:RUN_PART12_INTEGRATION = 'true'

.\mvnw.cmd clean verify
if ($LASTEXITCODE -ne 0) { throw 'Maven verification failed. Inspect target/surefire-reports.' }
$reports = Get-ChildItem 'target/surefire-reports/TEST-*.xml'
$total = 0
$skipped = 0
foreach ($report in $reports) {
    $suite = ([xml](Get-Content $report.FullName -Raw)).testsuite
    $total += [int]$suite.tests
    $skipped += [int]$suite.skipped
}
if ($total -lt 175 -or $skipped -gt 0) { throw "Unexpected coverage. Total $total, skipped $skipped" }
Write-Host "Passed $total tests" -ForegroundColor Green
if ($StartApi) {
    java -jar .\target\demo-0.0.1-SNAPSHOT.jar
    if ($LASTEXITCODE -ne 0) { throw 'API process stopped with an error.' }
}
