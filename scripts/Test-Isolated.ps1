$ErrorActionPreference = "Stop"
$project = "dk-tests-" + ([guid]::NewGuid().ToString("N"))
$flags = @("RUN_BACKEND_INTEGRATION","RUN_PART11_INTEGRATION","RUN_PART12_INTEGRATION","RUN_PART17_INTEGRATION","RUN_REDIS_AUTH_TESTS")
$saved = @{}
Push-Location (Join-Path $PSScriptRoot "..")
try {
    foreach ($flag in $flags) {
        $saved[$flag] = [Environment]::GetEnvironmentVariable($flag, "Process")
        [Environment]::SetEnvironmentVariable($flag,"true","Process")
    }
    docker compose -p $project -f compose.inventory-test.yml up -d --wait
    if ($LASTEXITCODE -ne 0) { throw "Test containers unavailable. Check Docker and ports 15432 and 16379." }
    .\mvnw.cmd -B -ntp clean verify
    if ($LASTEXITCODE -ne 0) { throw "Verification failed. See target/surefire-reports." }
    docker compose -p $project -f compose.inventory-test.yml cp verification/recovery.sh postgres:/tmp/dk-recovery.sh
    if ($LASTEXITCODE -ne 0) { throw "Could not prepare isolated restore check." }
    docker compose -p $project -f compose.inventory-test.yml exec -T -e DK_EPHEMERAL=yes postgres sh -c "tr -d '\015' < /tmp/dk-recovery.sh | sh -s"
    if ($LASTEXITCODE -ne 0) { throw "Disposable database restore check failed." }
} finally {
    foreach ($flag in $flags) {
        [Environment]::SetEnvironmentVariable($flag,$saved[$flag],"Process")
    }
    try { docker compose -p $project -f compose.inventory-test.yml down } finally { Pop-Location }
}
